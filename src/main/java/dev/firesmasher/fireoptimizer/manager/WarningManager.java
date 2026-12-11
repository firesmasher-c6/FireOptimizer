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

package dev.firesmasher.fireoptimizer.manager;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.analysis.ConnectedComponentAnalyzer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.Map.Entry;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import dev.firesmasher.fireoptimizer.util.Sched;
import org.bukkit.OfflinePlayer;
import org.bukkit.BanList.Type;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

public final class WarningManager {
   private final FireOptimizer plugin;
   private final Map<String, UUID> blockOwners = new LinkedHashMap<>();
   private final Map<UUID, String> ownerNames = new HashMap<>();
   private final Map<UUID, Integer> warningCounts = new HashMap<>();
   private final Map<UUID, String> playerNames = new HashMap<>();
   private final Map<UUID, List<Map<?, ?>>> warningHistory = new HashMap<>();
   private final Map<UUID, Map<String, Long>> handledDetections = new HashMap<>();
   private final Map<String, WarningManager.Interaction> blockInteractions = new LinkedHashMap<>();
   private final Map<String, WarningManager.Interaction> chunkPresence = new LinkedHashMap<>();
   private volatile boolean dirty;
   private Sched.Handle saveTask;

   public WarningManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public synchronized void recordPlacement(Block block, Player player) {
      this.recordOwner(block, player);
      this.recordPresence(player, block.getLocation());
   }

   private void recordOwner(Block block, Player player) {
      if (ConnectedComponentAnalyzer.isMachineComponent(block.getType())) {
         this.blockOwners.put(blockKey(block), player.getUniqueId());
         this.ownerNames.put(player.getUniqueId(), player.getName());
         this.dirty = true;
         int maximumOwners = Math.max(1, this.plugin.getSettings().getInt("lag-detection.ownership.maximum-records", 100000));

         while (this.blockOwners.size() > maximumOwners) {
            this.blockOwners.remove(this.blockOwners.keySet().iterator().next());
         }
      }
   }

   public synchronized void recordBreak(Block block) {
      if (this.blockOwners.remove(blockKey(block)) != null) {
         this.dirty = true;
      }
   }

   /** A player used a lever, button, plate or machine block: remembered as a clue for who runs a machine. */
   public synchronized void recordInteraction(Block block, Player player) {
      if (isInteractive(block.getType())) {
         put(this.blockInteractions, blockKey(block), new WarningManager.Interaction(player.getUniqueId(), player.getName(), System.currentTimeMillis()));
         this.recordPresence(player, block.getLocation());
      }
   }

   /** Called when a player enters a new chunk (or places / uses something); remembers who was last around each chunk. */
   public synchronized void recordPresence(Player player, Location location) {
      if (location.getWorld() != null) {
         String key = chunkKey(location.getWorld().getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
         put(this.chunkPresence, key, new WarningManager.Interaction(player.getUniqueId(), player.getName(), System.currentTimeMillis()));
      }
   }

   /** The player who reliably owns the machine: most of its attributed blocks were placed by one player. */
   public synchronized WarningManager.PlayerIdentity identifyOwner(List<Block> components) {
      int minimum = Math.max(1, this.plugin.getSettings().getInt("lag-detection.ownership.minimum-attributed-components", 2));
      double dominance = Math.max(0.5D, Math.min(1.0D, this.plugin.getSettings().getDouble("lag-detection.ownership.dominance", 0.6D)));
      UUID owner = verifiedOwner(components.stream().map(block -> this.blockOwners.get(blockKey(block))).toList(), minimum, dominance);
      if (owner == null) {
         return null;
      }

      String name = this.resolveName(owner, null);
      return name != null ? new WarningManager.PlayerIdentity(owner, name) : null;
   }

   /**
    * Best guess of who is behind a machine when nobody owns it reliably: the last player to use one of its
    * levers/buttons/blocks, else the nearest online player, else whoever was last seen in its chunks.
    * Only used to name a suspect in alerts - never to punish.
    */
   public synchronized WarningManager.Suspect identifySuspect(Location location, List<Block> components) {
      if (location == null || location.getWorld() == null || !this.plugin.getSettings().getBoolean("lag-detection.ownership.suspect.enabled", true)) {
         return null;
      }

      long now = System.currentTimeMillis();
      long window = Math.max(1L, this.plugin.getSettings().getLong("lag-detection.ownership.suspect.window-minutes", 30L)) * 60000L;
      double radius = Math.max(4.0D, this.plugin.getSettings().getDouble("lag-detection.ownership.suspect.nearby-radius", 64.0D));
      WarningManager.Interaction best = null;
      for (Block block : components) {
         WarningManager.Interaction interaction = this.blockInteractions.get(blockKey(block));
         if (interaction != null && now - interaction.time() <= window && (best == null || interaction.time() > best.time())) {
            best = interaction;
         }
      }

      if (best != null) {
         return new WarningManager.Suspect(best.id(), this.resolveName(best.id(), best.name()), "last used");
      }

      Player nearest = null;
      double nearestDistance = radius * radius;
      for (Player player : location.getWorld().getPlayers()) {
         try {
            if (player.getGameMode() != GameMode.SPECTATOR) {
               Location at = player.getLocation();
               double distance = at.getWorld() == location.getWorld() ? at.distanceSquared(location) : Double.MAX_VALUE;
               if (distance <= nearestDistance) {
                  nearest = player;
                  nearestDistance = distance;
               }
            }
         } catch (RuntimeException ignored) {
            // Folia: a player owned by another region cannot be read from here.
         }
      }

      if (nearest != null) {
         return new WarningManager.Suspect(nearest.getUniqueId(), nearest.getName(), "nearby");
      }

      Set<String> chunks = new LinkedHashSet<>();
      chunks.add(chunkKey(location.getWorld().getUID(), location.getBlockX() >> 4, location.getBlockZ() >> 4));
      for (Block block : components) {
         chunks.add(chunkKey(block.getWorld().getUID(), block.getX() >> 4, block.getZ() >> 4));
      }

      for (String chunk : chunks) {
         WarningManager.Interaction seen = this.chunkPresence.get(chunk);
         if (seen != null && now - seen.time() <= window && (best == null || seen.time() > best.time())) {
            best = seen;
         }
      }

      return best == null ? null : new WarningManager.Suspect(best.id(), this.resolveName(best.id(), best.name()), "last seen here");
   }

   private String resolveName(UUID id, String fallback) {
      String name = this.playerNames.getOrDefault(id, this.ownerNames.get(id));
      if (name == null || name.isBlank()) {
         name = this.plugin.getServer().getOfflinePlayer(id).getName();
      }

      return name != null && !name.isBlank() ? name : fallback;
   }

   /** The player who placed most attributed blocks, if there are enough of them and they hold a clear majority. */
   static UUID verifiedOwner(List<UUID> componentOwners, int minimum, double dominance) {
      Map<UUID, Integer> counts = new HashMap<>();
      int attributed = 0;
      for (UUID componentOwner : componentOwners) {
         if (componentOwner != null) {
            counts.merge(componentOwner, 1, Integer::sum);
            attributed++;
         }
      }

      if (attributed < Math.max(1, minimum)) {
         return null;
      }

      Entry<UUID, Integer> top = counts.entrySet().stream().max(Entry.comparingByValue()).orElse(null);
      return top != null && (double)top.getValue().intValue() / attributed >= dominance ? top.getKey() : null;
   }

   private static boolean isInteractive(Material type) {
      String name = type.name();
      return ConnectedComponentAnalyzer.isMachineComponent(type)
         || type == Material.LEVER
         || type == Material.TRIPWIRE
         || name.endsWith("_BUTTON")
         || name.endsWith("_PRESSURE_PLATE");
   }

   private static <V> void put(Map<String, V> map, String key, V value) {
      map.remove(key);
      map.put(key, value);
      while (map.size() > 20000) {
         map.remove(map.keySet().iterator().next());
      }
   }

   private Path ownersFile() {
      return this.plugin.getDataManager().dataDirectory().resolve("block-owners.dat");
   }

   /** Loads block owners saved by an earlier run (data/block-owners.dat). */
   public synchronized void load() {
      Path file = this.ownersFile();
      if (!Files.isRegularFile(file)) {
         return;
      }

      try {
         for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] parts = line.split("\\|", 3);
            if (parts.length == 3) {
               try {
                  if (parts[0].equals("N")) {
                     this.ownerNames.put(UUID.fromString(parts[1]), parts[2]);
                  } else if (parts[0].equals("B")) {
                     this.blockOwners.put(parts[1], UUID.fromString(parts[2]));
                  }
               } catch (IllegalArgumentException ignored) {
               }
            }
         }
      } catch (IOException exception) {
         this.plugin.getLogger().warning("Could not read block-owners.dat: " + exception.getMessage());
      }
   }

   /** Saves block owners every few minutes (off the main thread) so ownership survives restarts. */
   public void start() {
      if (this.saveTask == null) {
         this.saveTask = Sched.timer(this.plugin, () -> {
            if (this.dirty) {
               List<String> rows = this.snapshot();
               Sched.async(this.plugin, () -> this.write(rows));
            }
         }, 6000L, 6000L);
      }
   }

   /** Stops the save timer and writes the owners one last time. */
   public void stop() {
      if (this.saveTask != null) {
         this.saveTask.cancel();
         this.saveTask = null;
      }

      if (this.dirty) {
         this.write(this.snapshot());
      }
   }

   private synchronized List<String> snapshot() {
      this.dirty = false;
      List<String> rows = new ArrayList<>();
      for (Entry<UUID, String> entry : this.ownerNames.entrySet()) {
         rows.add("N|" + entry.getKey() + "|" + entry.getValue());
      }

      for (Entry<String, UUID> entry : this.blockOwners.entrySet()) {
         rows.add("B|" + entry.getKey() + "|" + entry.getValue());
      }

      return rows;
   }

   private synchronized void write(List<String> rows) {
      Path file = this.ownersFile();
      Path temp = file.resolveSibling("block-owners.dat.tmp");
      try {
         Files.write(temp, rows, StandardCharsets.UTF_8);
         try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
         } catch (IOException atomicFailure) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException exception) {
         this.dirty = true;
         this.plugin.getLogger().warning("Could not write block-owners.dat: " + exception.getMessage());
      }
   }

   public synchronized WarningManager.WarningResult warn(
      WarningManager.PlayerIdentity player, String detectionId, Location location, String machineType, String reason, String severity
   ) {
      if (!this.plugin.getSettings().getBoolean("warnings.enabled", true)) {
         return new WarningManager.WarningResult(false, this.warningCounts.getOrDefault(player.id(), 0), false);
      }

      long now = System.currentTimeMillis();
      long duplicateWindow = Math.max(1L, this.plugin.getSettings().getLong("warnings.detection-cooldown-seconds", 120L)) * 1000L;
      Map<String, Long> handled = this.handledDetections.computeIfAbsent(player.id(), ignored -> new HashMap<>());
      Long previousDetection = handled.get(detectionId);
      if (previousDetection != null && now - previousDetection < duplicateWindow) {
         return new WarningManager.WarningResult(false, this.warningCounts.getOrDefault(player.id(), 0), false);
      }

      handled.entrySet().removeIf(entryx -> now - (Long)entryx.getValue() > duplicateWindow * 3L);
      handled.put(detectionId, now);
      int maximum = this.maximum();
      int previousCount = this.warningCounts.getOrDefault(player.id(), 0);
      int count = Math.min(maximum, previousCount + 1);
      this.warningCounts.put(player.id(), count);
      this.playerNames.put(player.id(), player.name());
      Map<String, Object> entry = new HashMap<>();
      entry.put("time", now);
      entry.put("detection", detectionId);
      entry.put("world", location.getWorld().getName());
      entry.put("x", location.getBlockX());
      entry.put("y", location.getBlockY());
      entry.put("z", location.getBlockZ());
      entry.put("type", machineType);
      entry.put("reason", reason);
      entry.put("severity", severity);
      this.warningHistory.computeIfAbsent(player.id(), ignored -> new ArrayList<>()).add(entry);
      return new WarningManager.WarningResult(true, count, false);
   }

   public void applyDetectionAction(
      String action, WarningManager.PlayerIdentity player, String detectionId, Location location, String machineType, String reason, String severity
   ) {
      switch (action) {
         case "WARNING":
            this.warn(player, detectionId, location, machineType, reason, severity);
            break;
         case "KICK":
            Player onlinePlayer = this.plugin.getServer().getPlayer(player.id());
            if (onlinePlayer != null) {
               Sched.entity(this.plugin, onlinePlayer, () -> onlinePlayer.kick(this.plugin.getMessageManager().component("warning.kick", Map.of("reason", reason))));
            }
            break;
         case "BAN":
            int days = Math.max(
               1,
               Math.min(3650, this.plugin.getSettings().getInt("lag-detection.punishment.ban-days", this.plugin.getSettings().getInt("warnings.ban-days", 30)))
            );
            String banReason = reason + " (duration: " + days + " days)";
            Date expiration = new Date(System.currentTimeMillis() + days * 86400000L);
            this.plugin.getServer().getBanList(Type.NAME).addBan(player.name(), banReason, expiration, "FireOptimizer");
            Player bannedPlayer = this.plugin.getServer().getPlayer(player.id());
            if (bannedPlayer != null) {
               Sched.entity(this.plugin, bannedPlayer, () -> bannedPlayer.kick(this.plugin.getMessageManager().component("warning.ban", Map.of("reason", banReason))));
            }

            this.plugin.getLogger().warning("Banned " + player.name() + " for " + days + " days after a confirmed lag-machine detection.");
         case "ALERT":
            break;
         default:
            throw new IllegalArgumentException("Unsupported lag-detection action: " + action);
      }
   }

   public synchronized int count(UUID playerId) {
      return this.warningCounts.getOrDefault(playerId, 0);
   }

   public synchronized int maximum() {
      return Math.max(1, this.plugin.getSettings().getInt("warnings.maximum", 10));
   }

   public synchronized String name(UUID playerId) {
      return this.playerNames.getOrDefault(playerId, playerId.toString());
   }

   public synchronized List<Map<?, ?>> history(UUID playerId) {
      return List.copyOf(this.warningHistory.getOrDefault(playerId, List.of()));
   }

   public synchronized List<WarningManager.PlayerRecord> records() {
      return this.warningCounts
         .entrySet()
         .stream()
         .map(entry -> new WarningManager.PlayerRecord(entry.getKey(), this.name(entry.getKey()), entry.getValue()))
         .sorted(Comparator.comparing(WarningManager.PlayerRecord::name, String.CASE_INSENSITIVE_ORDER))
         .toList();
   }

   public synchronized UUID findPlayer(String name) {
      return this.playerNames.entrySet().stream().filter(entry -> entry.getValue().equalsIgnoreCase(name)).map(Entry::getKey).findFirst().orElse(null);
   }

   public synchronized void reset(UUID playerId) {
      this.warningCounts.put(playerId, 0);
   }

   public synchronized int adjust(UUID playerId, String name, int delta) {
      int value = (int)Math.max(0L, Math.min(this.maximum(), (long)this.warningCounts.getOrDefault(playerId, 0).intValue() + delta));
      this.warningCounts.put(playerId, value);
      this.playerNames.put(playerId, name);
      return value;
   }

   public synchronized int set(UUID playerId, String name, int value) {
      if (value >= 0 && value <= this.maximum()) {
         this.warningCounts.put(playerId, value);
         this.playerNames.put(playerId, name);
         return value;
      } else {
         throw new IllegalArgumentException("Warning count must be between 0 and " + this.maximum() + ".");
      }
   }

   private static String chunkKey(UUID world, int chunkX, int chunkZ) {
      return world + "@" + chunkX + "," + chunkZ;
   }

   private static String blockKey(Block block) {
      return block.getWorld().getUID() + "/" + block.getX() + "," + block.getY() + "," + block.getZ();
   }

   public record PlayerIdentity(UUID id, String name) {
   }

   public record Suspect(UUID id, String name, String source) {
   }

   private record Interaction(UUID id, String name, long time) {
   }

   public record PlayerRecord(UUID id, String name, int count) {
   }

   public record WarningResult(boolean issued, int count, boolean banned) {
   }
}
