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

package dev.firesmasher.fireoptimizer.freeze;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.analysis.ConnectedComponentAnalyzer;
import dev.firesmasher.fireoptimizer.detector.BlockActivityDetector;
import dev.firesmasher.fireoptimizer.detector.MachineComponentDetector;
import dev.firesmasher.fireoptimizer.model.FrozenMachine;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

public final class FreezeManager {
   private final FireOptimizer plugin;
   private final Map<String, FrozenMachine> machines = java.util.Collections.synchronizedMap(new LinkedHashMap<>());
   /** world id -> packed block position -> ids of the machines that own it. Lock-free reads: this sits on the BlockPhysicsEvent hot path. */
   private final Map<UUID, Map<Long, Set<String>>> frozenBlocks = new ConcurrentHashMap<>();
   private final Map<String, Long> verificationLastActivity = new ConcurrentHashMap<>();
   private final AtomicBoolean saveQueued = new AtomicBoolean();
   private final Object ioLock = new Object();

   public FreezeManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private File file() {
      return new File(this.plugin.getDataManager().dataDirectory().toFile(), "frozen.yml");
   }

   private boolean persistent() {
      return this.plugin.getSettings().getBoolean("freeze.persist", true);
   }

   /**
    * Restores machines that were frozen before the last restart (frozen.yml).
    * Safe to call again on reload: machines already protected in memory are kept, missing ones are added.
    */
   public synchronized int load() {
      File file = this.file();
      if (!this.persistent() || !file.isFile()) {
         return 0;
      }

      YamlConfiguration yaml = new YamlConfiguration();
      try {
         yaml.load(file);
      } catch (IOException | InvalidConfigurationException exception) {
         try {
            File corrupt = new File(file.getParentFile(), "frozen.yml.corrupt-" + System.currentTimeMillis());
            Files.copy(file.toPath(), corrupt.toPath(), StandardCopyOption.REPLACE_EXISTING);
            this.plugin.getLogger().warning("frozen.yml could not be read (" + exception.getMessage() + "); a copy was kept as " + corrupt.getName() + ".");
         } catch (IOException ignored) {
            this.plugin.getLogger().warning("frozen.yml could not be read: " + exception.getMessage());
         }

         return 0;
      }

      ConfigurationSection section = yaml.getConfigurationSection("machines");
      if (section == null) {
         return 0;
      }

      int restored = 0;
      long now = System.currentTimeMillis();
      for (String key : section.getKeys(false)) {
         ConfigurationSection m = section.getConfigurationSection(key);
         if (m == null) {
            continue;
         }

         try {
            List<FrozenMachine.BlockCoordinate> components = new ArrayList<>();
            for (String raw : m.getStringList("components")) {
               String[] p = raw.split(",");
               components.add(new FrozenMachine.BlockCoordinate(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
            }

            FrozenMachine machine = new FrozenMachine(
               m.getString("id"),
               m.getString("world"),
               UUID.fromString(m.getString("world-id")),
               m.getInt("x"),
               m.getInt("y"),
               m.getInt("z"),
               m.getString("reason", "unknown"),
               m.getInt("activity", 0),
               m.getLong("frozen-at", now),
               0L,
               m.getString("severity", "LOW"),
               m.getString("status", "FROZEN"),
               components
            );
            FrozenMachine existing = machine.id() == null ? null : this.machines.get(machine.id());
            if (existing != null && isProtected(existing)) {
               this.addBlockIndex(existing);
            } else if (machine.id() != null && isProtected(machine) && !components.isEmpty()) {
               restored++;
               this.machines.put(machine.id(), machine);
               this.addBlockIndex(machine);
               if ("VERIFYING".equalsIgnoreCase(machine.status())) {
                  this.verificationLastActivity.put(machine.id(), now);
               }
            }
         } catch (RuntimeException exception) {
            this.plugin.getLogger().warning("Skipped an unreadable entry in frozen.yml: " + key);
         }
      }

      if (restored > 0) {
         this.plugin.getLogger().info("Restored " + restored + " frozen machine(s) from frozen.yml (" + this.activeCount() + " active).");
      }

      return restored;
   }

   /** Writes the current frozen machines to frozen.yml (also called on shutdown). */
   public void flush() {
      this.writeSnapshot();
   }

   /** Queues a write of frozen.yml off the main thread; several requests in a row become one write. */
   private void save() {
      if (!this.persistent()) {
         return;
      }

      if (!this.plugin.isEnabled() || !this.saveQueued.compareAndSet(false, true)) {
         if (!this.plugin.isEnabled()) {
            this.writeSnapshot();
         }

         return;
      }

      try {
         dev.firesmasher.fireoptimizer.util.Sched.async(this.plugin, () -> {
            this.saveQueued.set(false);
            this.writeSnapshot();
         });
      } catch (RuntimeException exception) {
         this.saveQueued.set(false);
         this.writeSnapshot();
      }
   }

   private void writeSnapshot() {
      if (!this.persistent()) {
         return;
      }

      YamlConfiguration yaml = new YamlConfiguration();
      int index = 0;
      for (FrozenMachine machine : this.list()) {
         String base = "machines.m" + index++ + ".";
         yaml.set(base + "id", machine.id());
         yaml.set(base + "world", machine.world());
         yaml.set(base + "world-id", machine.worldId().toString());
         yaml.set(base + "x", machine.x());
         yaml.set(base + "y", machine.y());
         yaml.set(base + "z", machine.z());
         yaml.set(base + "reason", machine.reason());
         yaml.set(base + "activity", machine.activityLevel());
         yaml.set(base + "frozen-at", machine.frozenAt());
         yaml.set(base + "severity", machine.severity());
         yaml.set(base + "status", machine.status());
         yaml.set(base + "components", machine.components().stream().map(c -> c.x() + "," + c.y() + "," + c.z()).toList());
      }

      synchronized (this.ioLock) {
         try {
            File target = this.file();
            File temp = new File(target.getParentFile(), "frozen.yml.tmp");
            yaml.save(temp);
            try {
               Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailure) {
               Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
         } catch (IOException exception) {
            this.plugin.getLogger().warning("Could not write frozen.yml: " + exception.getMessage());
         }
      }
   }

   /** Unfreezes every active machine and returns how many were restored. */
   public int unfreezeAll() {
      int count = 0;
      for (String id : this.list().stream().map(FrozenMachine::id).toList()) {
         if (this.unfreeze(id)) {
            count++;
         }
      }

      return count;
   }

   /**
    * Human-readable machine ID: {@code <world>-<x>.<y>.<z>-<chunkX>-<chunkZ>}, e.g. {@code world-120.64.-33-7--3}.
    * Lower-cased so it can be typed and tab-completed; whitespace in the world name becomes an underscore.
    */
   public static String machineId(Location location) {
      String world = location.getWorld().getName().trim().replaceAll("\\s+", "_").toLowerCase(Locale.ROOT);
      return world
         + "-"
         + location.getBlockX()
         + "."
         + location.getBlockY()
         + "."
         + location.getBlockZ()
         + "-"
         + (location.getBlockX() >> 4)
         + "-"
         + (location.getBlockZ() >> 4);
   }

   /** The lowest component block; the ID and the stored coordinates are anchored there so both always agree. */
   static Location anchor(Location fallback, MachineComponentDetector.MachineAnalysis analysis) {
      return analysis.components()
         .stream()
         .min(Comparator.comparingInt(Block::getX).thenComparingInt(Block::getY).thenComparingInt(Block::getZ))
         .<Location>map(Block::getLocation)
         .orElse(fallback);
   }

   public static String machineId(Location fallback, MachineComponentDetector.MachineAnalysis analysis) {
      return machineId(anchor(fallback, analysis));
   }

   public FreezeManager.FreezeResult freeze(
      Location location, MachineComponentDetector.MachineAnalysis analysis, String reason, int activityLevel, String severity
   ) {
      if (!this.plugin.getSettings().getBoolean("freeze.enabled", true)) {
         throw new IllegalStateException("Machine freezing is disabled in config.yml.");
      }

      if (location == null || location.getWorld() == null || analysis == null || !analysis.confirmed()) {
         throw new IllegalStateException("The machine analysis is not confirmed or has no loaded world.");
      }

      if (analysis.components().isEmpty()) {
         throw new IllegalStateException("The confirmed machine has no controllable components.");
      }

      World world = location.getWorld();
      List<FrozenMachine.BlockCoordinate> coordinates = new ArrayList<>();

      for (Block block : analysis.components()) {
         if (!block.getWorld().getUID().equals(world.getUID()) || !world.isChunkLoaded(block.getX() >> 4, block.getZ() >> 4)) {
            throw new IllegalStateException("A machine component is in another or unloaded world chunk.");
         }

         // On Folia a component outside the calling thread's region cannot be re-read; trust the analysis there.
         if (dev.firesmasher.fireoptimizer.util.Sched.readable(world, block.getX() >> 4, block.getZ() >> 4)
            && !ConnectedComponentAnalyzer.isMachineComponent(block.getType())) {
            throw new IllegalStateException("A machine component changed before it could be frozen.");
         }

         coordinates.add(new FrozenMachine.BlockCoordinate(block.getX(), block.getY(), block.getZ()));
      }

      List<FrozenMachine.BlockCoordinate> uniqueCoordinates = coordinates.stream().distinct().toList();
      if (uniqueCoordinates.isEmpty()) {
         throw new IllegalStateException("The confirmed machine has no controllable components.");
      } else {
         Location anchor = anchor(location, analysis);
         String id = machineId(anchor);
         FrozenMachine previous = this.machines.get(id);
         if (previous != null && isProtected(previous)) {
            this.addBlockIndex(previous);
            return new FreezeManager.FreezeResult(previous, false);
         } else {
            long now = System.currentTimeMillis();
            FrozenMachine machine = new FrozenMachine(
               id,
               world.getName(),
               world.getUID(),
               anchor.getBlockX(),
               anchor.getBlockY(),
               anchor.getBlockZ(),
               reason,
               activityLevel,
               now,
               0L,
               severity,
               "VERIFYING",
               uniqueCoordinates
            );
            this.machines.put(id, machine);
            this.verificationLastActivity.put(id, now);
            this.addBlockIndex(machine);
            boolean verified = uniqueCoordinates.stream().allMatch(coordinate -> this.isFrozen(world, coordinate.x(), coordinate.y(), coordinate.z()));
            if (!verified) {
               this.unfreeze(id);
               throw new IllegalStateException("Not all machine components could be protected from activation.");
            } else {
               this.save();
               return new FreezeManager.FreezeResult(machine, true);
            }
         }
      }
   }

   public boolean unfreeze(String id) {
      FrozenMachine machine = this.find(id);
      if (machine != null && isProtected(machine)) {
         this.removeBlockIndex(machine);
         FrozenMachine unfrozen = new FrozenMachine(
            machine.id(),
            machine.world(),
            machine.worldId(),
            machine.x(),
            machine.y(),
            machine.z(),
            machine.reason(),
            machine.activityLevel(),
            machine.frozenAt(),
            System.currentTimeMillis(),
            machine.severity(),
            "UNFROZEN",
            machine.components()
         );
         this.machines.put(machine.id(), unfrozen);
         this.verificationLastActivity.remove(machine.id());
         this.save();
         return true;
      } else {
         return false;
      }
   }

   public boolean isFrozen(Location location) {
      return location != null
         && location.getWorld() != null
         && this.isFrozen(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
   }

   public boolean isFrozen(Block block) {
      return block != null && this.isFrozen(block.getWorld(), block.getX(), block.getY(), block.getZ());
   }

   /** Cheap check for listeners: false means nothing is frozen anywhere, so there is nothing to look up. */
   public boolean hasFrozen() {
      return !this.frozenBlocks.isEmpty();
   }

   public boolean shouldCancelPiston(Block piston, List<Block> movedBlocks) {
      if (this.frozenBlocks.isEmpty()) {
         return false;
      }

      if (this.isFrozen(piston)) {
         return true;
      }

      for (Block block : movedBlocks) {
         if (this.isFrozen(block)) {
            return true;
         }
      }

      return false;
   }

   public FrozenMachine find(String id) {
      if (id != null && !id.isBlank()) {
         List<FrozenMachine> all;
         synchronized (this.machines) {
            all = new ArrayList<>(this.machines.values());
         }

         FrozenMachine exact = all.stream().filter(machine -> machine.id().equalsIgnoreCase(id)).findFirst().orElse(null);
         if (exact != null) {
            return exact;
         }

         String prefix = id.toLowerCase(Locale.ROOT);
         List<FrozenMachine> matches = all.stream().filter(machine -> machine.id().startsWith(prefix)).toList();
         return matches.size() == 1 ? matches.getFirst() : null;
      } else {
         return null;
      }
   }

   public List<FrozenMachine> list() {
      List<FrozenMachine> copy;
      synchronized (this.machines) {
         copy = new ArrayList<>(this.machines.values());
      }

      copy.removeIf(machine -> !isProtected(machine));
      return List.copyOf(copy);
   }

   public int activeCount() {
      int count = 0;
      synchronized (this.machines) {
         for (FrozenMachine machine : this.machines.values()) {
            if (isProtected(machine)) {
               count++;
            }
         }
      }

      return count;
   }

   public List<FrozenMachine> verifyPending(List<BlockActivityDetector.ActivitySnapshot> activity, long quietPeriodMillis) {
      return this.verifyPending(() -> activity, quietPeriodMillis);
   }

   /** The activity list is only built (a full scan of the counters) when a machine is actually being verified. */
   public List<FrozenMachine> verifyPending(Supplier<List<BlockActivityDetector.ActivitySnapshot>> activitySource, long quietPeriodMillis) {
      List<FrozenMachine> verifying = new ArrayList<>();
      for (FrozenMachine machine : this.list()) {
         if ("VERIFYING".equalsIgnoreCase(machine.status())) {
            verifying.add(machine);
         }
      }

      if (verifying.isEmpty()) {
         return List.of();
      }

      List<BlockActivityDetector.ActivitySnapshot> activity = activitySource.get();
      long now = System.currentTimeMillis();
      long quietPeriod = Math.max(1000L, quietPeriodMillis);
      List<FrozenMachine> verified = new ArrayList<>();

      for (FrozenMachine machine : verifying) {
         {
            long lastActivity = this.verificationLastActivity.getOrDefault(machine.id(), machine.frozenAt());
            Set<Long> componentKeys = new java.util.HashSet<>();
            for (FrozenMachine.BlockCoordinate coordinate : machine.components()) {
               componentKeys.add(pack(coordinate.x(), coordinate.y(), coordinate.z()));
            }

            for (BlockActivityDetector.ActivitySnapshot snapshot : activity) {
               if (snapshot.timestamp() > lastActivity
                  && machine.world().equals(snapshot.world())
                  && componentKeys.contains(pack(snapshot.x(), snapshot.y(), snapshot.z()))) {
                  lastActivity = snapshot.timestamp();
               }
            }

            this.verificationLastActivity.put(machine.id(), lastActivity);
            if (verificationQuiet(now, lastActivity, quietPeriod)) {
               FrozenMachine frozen = withStatus(machine, "FROZEN");
               this.machines.put(machine.id(), frozen);
               verified.add(frozen);
            }
         }
      }

      if (!verified.isEmpty()) {
         verified.forEach(machinex -> this.verificationLastActivity.remove(machinex.id()));
         this.save();
      }

      return List.copyOf(verified);
   }

   private static FrozenMachine withStatus(FrozenMachine machine, String status) {
      return new FrozenMachine(
         machine.id(),
         machine.world(),
         machine.worldId(),
         machine.x(),
         machine.y(),
         machine.z(),
         machine.reason(),
         machine.activityLevel(),
         machine.frozenAt(),
         machine.unfrozenAt(),
         machine.severity(),
         status,
         machine.components()
      );
   }

   static boolean verificationQuiet(long now, long lastActivity, long quietPeriodMillis) {
      return now >= lastActivity && now - lastActivity >= Math.max(1000L, quietPeriodMillis);
   }

   public void expire() {
      if (this.plugin.getSettings().getBoolean("freeze.auto-unfreeze", false)) {
         long duration = Math.max(1L, this.plugin.getSettings().getLong("freeze.auto-unfreeze-duration-seconds", 3600L)) * 1000L;
         long now = System.currentTimeMillis();
         this.list().stream().filter(machine -> now - machine.frozenAt() >= duration).map(FrozenMachine::id).toList().forEach(this::unfreeze);
      }
   }

   private static long pack(int x, int y, int z) {
      return ((long)(x & 0x3FFFFFF) << 38) | ((long)(z & 0x3FFFFFF) << 12) | ((y + 2048) & 0xFFFL);
   }

   private void addBlockIndex(FrozenMachine machine) {
      Map<Long, Set<String>> world = this.frozenBlocks.computeIfAbsent(machine.worldId(), ignored -> new ConcurrentHashMap<>());
      for (FrozenMachine.BlockCoordinate coordinate : machine.components()) {
         world.computeIfAbsent(pack(coordinate.x(), coordinate.y(), coordinate.z()), ignored -> ConcurrentHashMap.newKeySet()).add(machine.id());
      }
   }

   private void removeBlockIndex(FrozenMachine machine) {
      Map<Long, Set<String>> world = this.frozenBlocks.get(machine.worldId());
      if (world == null) {
         return;
      }

      for (FrozenMachine.BlockCoordinate coordinate : machine.components()) {
         long key = pack(coordinate.x(), coordinate.y(), coordinate.z());
         Set<String> ids = world.get(key);
         if (ids != null) {
            ids.remove(machine.id());
            if (ids.isEmpty()) {
               world.remove(key, ids);
            }
         }
      }

      if (world.isEmpty()) {
         this.frozenBlocks.remove(machine.worldId(), world);
      }
   }

   private boolean isFrozen(World world, int x, int y, int z) {
      if (this.frozenBlocks.isEmpty()) {
         return false;
      }

      Map<Long, Set<String>> positions = this.frozenBlocks.get(world.getUID());
      if (positions == null) {
         return false;
      }

      Set<String> ids = positions.get(pack(x, y, z));
      if (ids == null) {
         return false;
      }

      for (String id : ids) {
         FrozenMachine machine = this.machines.get(id);
         if (machine != null && isProtected(machine)) {
            return true;
         }
      }

      return false;
   }

   private static boolean isFrozen(FrozenMachine machine) {
      return "FROZEN".equalsIgnoreCase(machine.status());
   }

   private static boolean isProtected(FrozenMachine machine) {
      return isFrozen(machine) || "VERIFYING".equalsIgnoreCase(machine.status());
   }

   public record FreezeResult(FrozenMachine machine, boolean created) {
   }
}
