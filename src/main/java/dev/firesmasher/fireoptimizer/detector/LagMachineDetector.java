/*
 * ============================================================================
 *  GNU General Public License v3 (GPLv3)
 * ============================================================================
 *
 *  FireOptimizer  - FireSmasher (firesmasher-c6)
 *  KZOPTIMIZER    - Kaizen (arthurcpvp-tech)
 *  Full version  : 1.1.1+1.1.3
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * ----------------------------------------------------------------------------
 *  Links (FireSmasher):
 *    GitHub  : GitHub.com/firesmasher-c6
 *    X       : X.com/@FireSmasher
 *    YouTube : YouTube.com/@FireSmasher
 * ----------------------------------------------------------------------------
 * ============================================================================
 */

package dev.firesmasher.fireoptimizer.detector;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.analysis.ConnectedComponentAnalyzer;
import dev.firesmasher.fireoptimizer.analysis.MachineActivityAnalyzer;
import dev.firesmasher.fireoptimizer.analysis.SustainedImpactTracker;
import dev.firesmasher.fireoptimizer.freeze.FreezeManager;
import dev.firesmasher.fireoptimizer.manager.WarningManager;
import dev.firesmasher.fireoptimizer.model.ChunkData;
import dev.firesmasher.fireoptimizer.model.LagReport;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.monitor.TPSMonitor;
import dev.firesmasher.fireoptimizer.removal.MachineAnalyzer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import dev.firesmasher.fireoptimizer.util.Sched;

public final class LagMachineDetector {
   private final FireOptimizer plugin;
   private final PerformanceDetector performanceDetector;
   private final BlockActivityDetector activityDetector;
   private final PistonDetector pistonDetector;
   private final MachineComponentDetector componentDetector;
   private final MachineAnalyzer machineAnalyzer;
   private final MachineActivityAnalyzer activityAnalyzer;
   private final TPSMonitor tpsMonitor = new TPSMonitor();
   private final SustainedImpactTracker impactTracker = new SustainedImpactTracker();
   private final Map<String, Integer> confirmationScans = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<String, Long> lastConfirmed = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<String, Double> eventRates = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<String, LagMachineDetector.ConfirmedMachine> recentConfirmed = java.util.Collections.synchronizedMap(new LinkedHashMap<>());
   private final Map<String, Long> lastUnidentifiedAlert = new java.util.concurrent.ConcurrentHashMap<>();
   /** Per hot block: no machine analysis before this time. Stops the same flood fill from re-running every scan. */
   private final Map<String, Long> nextAnalysisAt = new java.util.concurrent.ConcurrentHashMap<>();
   private String cursorAfterKey;
   private long lastIdleCleanup;
   private Sched.Handle fastDetectionTask;

   public LagMachineDetector(FireOptimizer plugin) {
      this.plugin = plugin;
      this.performanceDetector = new PerformanceDetector(plugin);
      this.activityDetector = new BlockActivityDetector(plugin);
      this.pistonDetector = new PistonDetector(this.activityDetector);
      this.componentDetector = new MachineComponentDetector(plugin, new ConnectedComponentAnalyzer());
      this.machineAnalyzer = new MachineAnalyzer(this.componentDetector);
      int maxEntries = (int)Math.min(100000L, Math.max(2048L, plugin.getSettings().getInt("lag-detection.max-tracked-chunks", 4096) * 8L));
      long windowMillis = Math.max(1L, plugin.getSettings().getLong("lag-detection.window-seconds", 10L)) * 1000L;
      this.activityAnalyzer = new MachineActivityAnalyzer(maxEntries, windowMillis);
   }

   /** Activity of a frozen machine is being cancelled by FireOptimizer itself, so it must not keep the machine "hot". */
   private boolean isFrozenLocation(Location location) {
      return location != null && location.getWorld() != null && this.plugin.getFreezeManager().isFrozen(location);
   }

   public void record(String type, Location location) {
      if (this.activityDetector.enabled() && !this.isFrozenLocation(location)) {
         if ("piston-activity".equals(type)) {
            if (this.pistonDetector.record(location, 1) != null) {
               this.scheduleFastDetection();
            }
         } else {
            this.observe(type, location, 1);
            if (this.activityDetector.record(type, location) != null) {
               this.scheduleFastDetection();
            }
         }
      }
   }

   public void recordPiston(Location location, int movedBlocks) {
      if (this.activityDetector.enabled() && !this.isFrozenLocation(location)) {
         this.observe("piston-activity", location, movedBlocks);
         if (this.pistonDetector.record(location, movedBlocks) != null) {
            this.scheduleFastDetection();
         }
      }
   }

   public synchronized void stop() {
      if (this.fastDetectionTask != null) {
         this.fastDetectionTask.cancel();
         this.fastDetectionTask = null;
      }
   }

   private synchronized void scheduleFastDetection() {
      if (this.fastDetectionTask == null) {
         int passes = Math.max(1, Math.min(8, this.plugin.getSettings().getInt("lag-detection.fast-detection-passes", 2)));
         long delay = Math.max(1L, this.plugin.getSettings().getLong("lag-detection.fast-detection-delay-ticks", 1L));
         int[] remainingPasses = new int[]{passes};
         this.fastDetectionTask = Sched.timer(this.plugin, () -> {
            try {
               this.processConfirmedMachines();
            } catch (RuntimeException exception) {
               this.stop();
               throw exception;
            }

            if (--remainingPasses[0] <= 0) {
               this.stop();
            }
         }, delay, delay);
      }
   }

   public void processConfirmedMachines() {
      if (this.plugin.getSettings().getBoolean("lag-detection.enabled", true)) {
         long now = System.currentTimeMillis();
         if (!this.activityDetector.maybeHot(now)) {
            this.idleCleanup(now);
            return;
         }

         double currentTps = this.tpsMonitor.oneMinute();
         double automaticTpsThreshold = this.plugin.getSettings().getDouble("lag-detection.automatic-tps-protection.threshold", 17.0);
         boolean tpsPressure = isAutomaticProtectionActive(currentTps, automaticTpsThreshold);
         boolean automaticProtectionActive = this.plugin.getSettings().getBoolean("lag-detection.automatic-tps-protection.enabled", true) && tpsPressure;
         int minimumScans = Math.max(2, this.plugin.getSettings().getInt("freeze.minimum-confirmation-scans", 2));
         long cooldown = Math.max(1L, this.plugin.getSettings().getLong("freeze.confirmation-cooldown-seconds", 120L)) * 1000L;
         boolean farmProtection = this.plugin.getSettings().getBoolean("lag-detection.farm-protection.enabled", true);
         double minimumMultiplier = farmProtection
            ? Math.max(
               1.0,
               this.plugin
                  .getSettings()
                  .getDouble(
                     "lag-detection.farm-protection.minimum-activity-multiplier",
                     this.plugin.getSettings().getDouble("freeze.minimum-events-over-threshold", 2.0)
                  )
            )
            : 1.0;
         int minimumComponents = Math.max(
            2,
            this.plugin
               .getSettings()
               .getInt("lag-detection.farm-protection.minimum-component-blocks", this.plugin.getSettings().getInt("freeze.minimum-component-blocks", 3))
         );
         int minimumFreezeComponents = Math.max(minimumComponents, this.plugin.getSettings().getInt("freeze.minimum-component-blocks", 10));
         int minimumImpactSamples = Math.max(1, this.plugin.getSettings().getInt("lag-detection.confirmation.minimum-impact-samples", 1));
         List<BlockActivityDetector.ActivitySnapshot> hotActivity = this.activityDetector.hotActivity();
         Set<String> hotKeys = new LinkedHashSet<>();
         hotActivity.forEach(activityx -> hotKeys.add(key(activityx)));
         Set<String> hotRateKeys = new LinkedHashSet<>();
         hotActivity.forEach(activityx -> hotRateKeys.add(this.eventRateKey(activityx)));
         Set<String> hotImpactKeys = new LinkedHashSet<>();
         hotActivity.forEach(activityx -> hotImpactKeys.add(key(activityx)));
         int scanLimit = Math.max(1, this.plugin.getSettings().getInt("freeze.max-analysis-candidates-per-scan", 8));
         int start = 0;
         if (this.cursorAfterKey != null && !hotActivity.isEmpty()) {
            for (int i = 0; i < hotActivity.size(); i++) {
               if (key(hotActivity.get(i)).equals(this.cursorAfterKey)) {
                  start = (i + 1) % hotActivity.size();
                  break;
               }
            }
         }

         if (tpsPressure) {
            scanLimit = Math.max(scanLimit, Math.min(128, this.plugin.getSettings().getInt("lag-detection.pressure-scan-candidates", 24)));
         }

         int visited = 0;
         int analysed = 0;
         long scanStarted = System.nanoTime();
         long scanBudget = tpsPressure ? 4_000_000L : 2_000_000L;

         for (int offset = 0; offset < hotActivity.size() && analysed < scanLimit; offset++) {
            if (analysed > 0 && System.nanoTime() - scanStarted > scanBudget) {
               break;
            }

            visited = offset + 1;
            BlockActivityDetector.ActivitySnapshot activity = hotActivity.get((start + offset) % hotActivity.size());
            String key = key(activity);
            Long holdUntil = this.nextAnalysisAt.get(key);
            if (holdUntil != null && now < holdUntil) {
               continue;
            }

            World activityWorld = this.plugin.getServer().getWorld(activity.world());
            if (activityWorld != null && this.plugin.getFreezeManager().isFrozen(activityWorld.getBlockAt(activity.x(), activity.y(), activity.z()))) {
               continue;
            }

            analysed++;
            int scans = this.confirmationScans.merge(key, 1, (previous, ignored) -> previous + 1);
            if (scans >= minimumScans || tpsPressure) {
               World world = this.plugin.getServer().getWorld(activity.world());
               if (world == null) {
                  this.confirmationScans.remove(key);
               } else {
               Runnable regionTask = () -> {
               if (!world.isChunkLoaded(activity.x() >> 4, activity.z() >> 4)) {
                  this.confirmationScans.remove(key);
                  return;
               }
               {
                  Location location = new Location(world, activity.x(), activity.y(), activity.z());
                  double eventsPerSecond = this.eventRates
                     .getOrDefault(
                        this.eventRateKey(activity),
                        (double)activity.count() / Math.max(1L, this.plugin.getSettings().getLong("lag-detection.window-seconds", 10L))
                     );
                  MachineAnalyzer.Analysis analysis = this.machineAnalyzer
                     .analyze(location, activity.type(), activity.count(), activity.threshold(), scans, eventsPerSecond);
                  this.nextAnalysisAt.put(key, now + (analysis.machine().confirmed() ? 1000L : 5000L));
                  if (!analysis.machine().confirmed()) {
                     String unidentifiedId = analysis.machine().components().isEmpty()
                        ? "unidentified:" + world.getUID() + ":" + (activity.x() >> 4) + ":" + (activity.z() >> 4)
                        : "unidentified:" + FreezeManager.machineId(location, analysis.machine());
                     if (tpsPressure && this.shouldNotifyUnidentified(unidentifiedId, now, cooldown)) {
                        String reason = activity.type()
                           + " activity reached "
                           + activity.count()
                           + "/"
                           + activity.threshold()
                           + " events while server TPS was "
                           + String.format(Locale.ROOT, "%.2f", currentTps)
                           + "; machine structure could not be identified reliably.";
                        this.plugin
                           .getLogger()
                           .warning(
                              "Unidentified lag activity at "
                                 + location.getWorld().getName()
                                 + " "
                                 + location.getBlockX()
                                 + ","
                                 + location.getBlockY()
                                 + ","
                                 + location.getBlockZ()
                                 + " type="
                                 + activity.type()
                                 + " reason="
                                 + reason
                                 + " freeze-status=NOT FROZEN: administrator review required"
                           );
                     }
                  } else if (analysis.confirmed(minimumComponents, minimumMultiplier)) {
                     String machineId = FreezeManager.machineId(location, analysis.machine());
                     Long last = this.lastConfirmed.get(machineId);
                     if (last != null && now - last < cooldown) {
                        this.nextAnalysisAt.put(key, last + cooldown);
                     }

                     if (last == null || now - last >= cooldown) {
                        PerformanceData performance = this.plugin.getPerformanceManager().latest();
                        long performanceMaxAge = Math.max(2L, this.plugin.getSettings().getLong("performance.interval-seconds", 10L)) * 2000L;
                        if (performance != null && (now < performance.timestamp() || now - performance.timestamp() > performanceMaxAge)) {
                           performance = null;
                        }

                        int impactSamples = performance == null ? 0 : this.impactTracker.observe(key, performance.timestamp(), this.serverImpact(performance));
                        boolean requiresServerImpact = farmProtection
                           && this.plugin.getSettings().getBoolean("lag-detection.farm-protection.require-server-impact", true)
                           && !isRepeatedMechanism(analysis.machine().type(), activity.type());
                        if (!requiresServerImpact || impactSamples >= minimumImpactSamples || tpsPressure) {
                           if (performance != null && "CRITICAL".equals(this.performanceDetector.severity(performance))) {
                              analysis = analysis.withSeverity("CRITICAL");
                           }

                           this.lastConfirmed.put(machineId, now);
                           this.nextAnalysisAt.put(key, now + cooldown);
                           WarningManager.PlayerIdentity owner = this.plugin.getWarningManager().identifyOwner(analysis.machine().components());
                           WarningManager.Suspect suspect = owner == null
                              ? this.plugin.getWarningManager().identifySuspect(location, analysis.machine().components())
                              : null;
                           String player = owner != null ? owner.name() : suspect != null ? suspect.name() + " (" + suspect.source() + ")" : "Unknown";
                           double confidence = confidence(analysis, impactSamples);
                           double minimumConfidence = Math.max(
                              0.0, Math.min(1.0, this.plugin.getSettings().getDouble("lag-detection.punishment.minimum-confidence", 0.9))
                           );
                           this.recentConfirmed.put(machineId, new LagMachineDetector.ConfirmedMachine(location.clone(), activity.type(), analysis, player));

                           while (this.recentConfirmed.size() > 50) {
                              this.recentConfirmed.remove(this.recentConfirmed.keySet().iterator().next());
                           }

                           String detectionReason = activity.type() + " (" + analysis.machine().type() + ")";
                           if (confidence >= minimumConfidence
                              && this.plugin.getSettings().getBoolean("lag-detection.farm-protection.automatic-mitigation", false)) {
                              ChunkData chunkData = ChunkData.from(
                                 activity.world(), activity.x(), activity.y(), activity.z(), activity.type(), activity.count(), activity.timestamp()
                              );
                              LagReport.Source source = new LagReport.Source(
                                 chunkData.world(),
                                 chunkData.chunkX(),
                                 chunkData.chunkZ(),
                                 activity.type().equals("redstone-clock") ? activity.count() : 0,
                                 activity.type().equals("hopper-clock") ? activity.count() : 0,
                                 activity.type().equals("entity-activity") ? activity.count() : 0,
                                 activity.type().equals("chunk-activity") ? activity.count() : 0,
                                 0,
                                 chunkData.blockX(),
                                 chunkData.blockY(),
                                 chunkData.blockZ(),
                                 chunkData.activityType(),
                                 analysis.severity(),
                                 activity.count(),
                                 activity.timestamp(),
                                 "Pending",
                                 activity.threshold()
                              );
                              this.plugin.getChunkOptimizer().mitigate(source);
                           }

                           String freezeStatus;
                           if (confidence < minimumConfidence) {
                              freezeStatus = "NOT FROZEN: confidence below configured minimum";
                           } else if ("SPAWNER_FARM".equals(analysis.machine().type()) || "MOB_GRINDER".equals(analysis.machine().type())) {
                              freezeStatus = "NOT FROZEN: farm protection";
                           } else if (!this.plugin.getSettings().getBoolean("freeze.auto-freeze", true)) {
                              freezeStatus = "NOT FROZEN: automatic freezing is disabled";
                           } else if (!automaticProtectionActive) {
                              freezeStatus = "NOT FROZEN: TPS above automatic-protection threshold " + automaticTpsThreshold;
                           } else if (analysis.machine().components().size() < minimumFreezeComponents) {
                              freezeStatus = "NOT FROZEN: component count below freeze minimum";
                           } else {
                              try {
                                 FreezeManager.FreezeResult result = this.plugin
                                    .getFreezeManager()
                                    .freeze(location, analysis.machine(), detectionReason, activity.count(), analysis.severity());
                                 freezeStatus = result.machine().status();
                              } catch (IllegalStateException exception) {
                                 freezeStatus = "FAILED: " + exception.getMessage();
                              }
                           }

                           String freezeLog = "Machine at "
                              + location.getWorld().getName()
                              + " "
                              + location.getBlockX()
                              + ","
                              + location.getBlockY()
                              + ","
                              + location.getBlockZ()
                              + " type="
                              + analysis.machine().type()
                              + " reason="
                              + detectionReason
                              + " freeze-status="
                              + freezeStatus;
                           if (freezeStatus.startsWith("FAILED:")) {
                              this.plugin.getLogger().warning(freezeLog);
                           } else {
                              this.plugin.getLogger().info(freezeLog);
                           }

                           boolean frozen = this.plugin.getFreezeManager().list().stream().anyMatch(machine -> machine.id().equals(machineId));
                           this.plugin.getAdminNotification().detected(location, detectionReason, machineId, player, frozen, freezeStatus);
                           this.plugin.getDiscordBotManager().detection(location, detectionReason, machineId, player, frozen);
                           if (owner == null) {
                              this.plugin
                                 .getLogger()
                                 .warning(
                                    "Confirmed "
                                       + analysis.machine().type()
                                       + " at "
                                       + location
                                       + " has no reliable owner attribution; administrators were notified."
                                 );
                           } else {
                              String action = this.configuredAction();
                              if (!"ALERT".equals(action) && confidence >= minimumConfidence) {
                                 this.plugin
                                    .getWarningManager()
                                    .applyDetectionAction(action, owner, machineId, location, analysis.machine().type(), detectionReason, analysis.severity());
                              } else if (!"ALERT".equals(action)) {
                                 this.plugin
                                    .getLogger()
                                    .info(
                                       "Detection action "
                                          + action
                                          + " withheld for "
                                          + machineId
                                          + ": confidence "
                                          + String.format(Locale.ROOT, "%.2f", confidence)
                                          + " is below the configured minimum or ownership is uncertain."
                                    );
                              }
                           }
                        }
                     }
                  }
               }
               };
               if (Sched.FOLIA) {
                  Sched.region(this.plugin, world, activity.x() >> 4, activity.z() >> 4, Sched.guard(this.plugin, "Machine analysis", regionTask));
               } else {
                  regionTask.run();
               }
               }
            }
         }

         if (visited > 0) {
            this.cursorAfterKey = key(hotActivity.get((start + visited - 1) % hotActivity.size()));
         }

         this.nextAnalysisAt.entrySet().removeIf(entry -> now >= entry.getValue() || !hotKeys.contains(entry.getKey()));

         this.confirmationScans.keySet().removeIf(keyx -> !hotKeys.contains(keyx));
         this.recentConfirmed.entrySet().removeIf(entry -> !hotKeys.contains(key(entry.getValue().location(), entry.getValue().activityType())));
         this.impactTracker.retain(hotImpactKeys);
         this.lastConfirmed.entrySet().removeIf(entry -> now - entry.getValue() > cooldown * 2L);
         this.lastUnidentifiedAlert.entrySet().removeIf(entry -> now - entry.getValue() > cooldown * 2L);
         this.eventRates.keySet().removeIf(keyx -> !hotRateKeys.contains(keyx));
         this.activityAnalyzer.prune(now);
      }
   }

   /** Nothing is near a threshold: drop per-machine state (at most once a second) and skip the full scan. */
   private void idleCleanup(long now) {
      if (now - this.lastIdleCleanup < 1000L) {
         return;
      }

      this.lastIdleCleanup = now;
      long cooldown = Math.max(1L, this.plugin.getSettings().getLong("freeze.confirmation-cooldown-seconds", 120L)) * 1000L;
      this.confirmationScans.clear();
      this.nextAnalysisAt.clear();
      this.recentConfirmed.clear();
      this.impactTracker.clear();
      this.eventRates.clear();
      this.cursorAfterKey = null;
      this.lastConfirmed.entrySet().removeIf(entry -> now - entry.getValue() > cooldown * 2L);
      this.lastUnidentifiedAlert.entrySet().removeIf(entry -> now - entry.getValue() > cooldown * 2L);
      this.activityAnalyzer.prune(now);
   }

   static boolean isAutomaticProtectionActive(double tps, double threshold) {
      return Double.isFinite(tps) && Double.isFinite(threshold) && tps <= threshold;
   }

   private boolean shouldNotifyUnidentified(String key, long now, long cooldown) {
      Long previous = this.lastUnidentifiedAlert.get(key);
      if (previous != null && now - previous < cooldown) {
         return false;
      }

      this.lastUnidentifiedAlert.put(key, now);
      return true;
   }

   private void observe(String type, Location location, int amount) {
      if (location == null || location.getWorld() == null) {
         return;
      }

      long now = System.currentTimeMillis();
      if (this.activityDetector.maybeHot(now)) {
         String key = dev.firesmasher.fireoptimizer.util.ChunkUtils.worldPrefix(location.getWorld().getUID()) + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ() + ":" + type;
         this.eventRates.put(key, this.activityAnalyzer.observe(key, now, amount).eventsPerSecond());
      }
   }

   private boolean serverImpact(PerformanceData performance) {
      double minimumTps = this.plugin.getSettings().getDouble("lag-detection.confirmation.server-impact-tps", 18.5);
      double minimumMspt = this.plugin.getSettings().getDouble("lag-detection.confirmation.server-impact-mspt", 50.0);
      return performance.tps1m() <= minimumTps || performance.mspt() >= minimumMspt;
   }

   private static double confidence(MachineAnalyzer.Analysis analysis, int impactSamples) {
      double activityRatio = (double)analysis.events() / Math.max(1, analysis.threshold());
      double activityScore = Math.min(0.1, Math.max(0.0, activityRatio - 1.0) * 0.1);
      double impactScore = Math.min(0.1, Math.max(0, impactSamples - 1) * 0.05);
      double structureScore = Math.min(0.05, analysis.machine().harmfulBlockCount() * 0.005);
      return Math.min(0.99, 0.8 + activityScore + impactScore + structureScore);
   }

   private static boolean isRepeatedMechanism(String machineType, String activityType) {
      return switch (machineType) {
         case "REDSTONE_CLOCK" -> "redstone-clock".equals(activityType);
         case "OBSERVER_SPAM" -> "observer-activity".equals(activityType);
         case "HOPPER_CLOCK" -> "hopper-clock".equals(activityType);
         case "TNT_SPAM" -> "tnt-activity".equals(activityType);
         case "GRAVITY_MACHINE" -> "falling-block-activity".equals(activityType);
         case "FLUID_MACHINE" -> "fluid-activity".equals(activityType);
         case "CRAFTER_SPAM" -> "crafter-activity".equals(activityType);
         default -> false;
      };
   }

   private static String affectedChunks(List<Block> components) {
      return components.stream().map(block -> (block.getX() >> 4) + "," + (block.getZ() >> 4)).distinct().sorted().collect(Collectors.joining("; "));
   }

   private String configuredAction() {
      String configured = this.plugin.getSettings().getString("lag-detection.punishment.action", "ALERT");
      String action = configured == null ? "ALERT" : configured.toUpperCase(Locale.ROOT);
      if (Set.of("ALERT", "WARNING", "KICK", "BAN").contains(action)) {
         return action;
      }

      this.plugin.getLogger().warning("Invalid lag-detection.punishment.action '" + configured + "'; using ALERT.");
      return "ALERT";
   }

   public List<LagMachineDetector.ConfirmedMachine> recentConfirmed() {
      synchronized (this.recentConfirmed) {
         return List.copyOf(this.recentConfirmed.values());
      }
   }

   public List<BlockActivityDetector.ActivitySnapshot> activitySnapshots() {
      return this.activityDetector.recentActivity();
   }

   private static String key(Location location, String type) {
      return location.getWorld().getName() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ() + ":" + type;
   }

   private static String key(BlockActivityDetector.ActivitySnapshot activity) {
      return activity.world() + ":" + activity.x() + ":" + activity.y() + ":" + activity.z() + ":" + activity.type();
   }

   private String eventRateKey(BlockActivityDetector.ActivitySnapshot activity) {
      World world = this.plugin.getServer().getWorld(activity.world());
      String worldId = world == null ? activity.world() : world.getUID().toString();
      return worldId + ":" + activity.x() + ":" + activity.y() + ":" + activity.z() + ":" + activity.type();
   }

   public LagReport report(PerformanceData performance) {
      ArrayList<LagReport.Source> sources = new ArrayList<>();
      if (!this.plugin.getConfiguration("config.yml").getBoolean("lag-detection.enabled", true)) {
         return new LagReport(System.currentTimeMillis(), "NORMAL", sources);
      }

      String performanceSeverity = this.performanceDetector.severity(performance);

      for (BlockActivityDetector.ActivitySnapshot activity : this.activityDetector.hotActivity()) {
         ChunkData chunkData = ChunkData.from(
            activity.world(), activity.x(), activity.y(), activity.z(), activity.type(), activity.count(), activity.timestamp()
         );
         String severity = severity(activity.count(), activity.threshold());
         if ("CRITICAL".equals(performanceSeverity) && !"CRITICAL".equals(severity)) {
            severity = "CRITICAL";
         }

         int redstone = activity.type().equals("redstone-clock") ? activity.count() : 0;
         int hoppers = activity.type().equals("hopper-clock") ? activity.count() : 0;
         int items = activity.type().equals("entity-activity") ? activity.count() : 0;
         int chunkLoads = activity.type().equals("chunk-activity") ? activity.count() : 0;
         sources.add(
            new LagReport.Source(
               chunkData.world(),
               chunkData.chunkX(),
               chunkData.chunkZ(),
               redstone,
               hoppers,
               items,
               chunkLoads,
               0,
               chunkData.blockX(),
               chunkData.blockY(),
               chunkData.blockZ(),
               chunkData.activityType(),
               severity,
               chunkData.activityCount(),
               chunkData.lastActivityAt(),
               "Pending",
               activity.threshold()
            )
         );
      }

      sources.sort(
         Comparator.<LagReport.Source>comparingInt(source -> severityRank(source.severity()))
            .reversed()
            .thenComparing(Comparator.comparingInt(LagReport.Source::activityCount).reversed())
      );
      String severity = sources.stream()
         .map(LagReport.Source::severity)
         .max(Comparator.comparingInt(LagMachineDetector::severityRank))
         .orElse(performanceSeverity);
      return new LagReport(System.currentTimeMillis(), severity, sources);
   }

   public int cleanupExpired() {
      return this.activityDetector.cleanupExpired();
   }

   private static String severity(int count, int threshold) {
      double ratio = (double)count / threshold;
      if (ratio >= 5.0) {
         return "CRITICAL";
      } else if (ratio >= 3.0) {
         return "HIGH";
      } else {
         return ratio >= 2.0 ? "MEDIUM" : "LOW";
      }
   }

   private static int severityRank(String value) {
      return switch (value) {
         case "CRITICAL" -> 4;
         case "HIGH" -> 3;
         case "MEDIUM" -> 2;
         case "LOW", "WARNING" -> 1;
         default -> 0;
      };
   }

   public record ConfirmedMachine(Location location, String activityType, MachineAnalyzer.Analysis analysis, String player) {
      public ConfirmedMachine {
         location = location.clone();
      }

      public String id() {
         return FreezeManager.machineId(this.location, this.analysis.machine());
      }
   }
}
