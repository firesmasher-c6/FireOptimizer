/*
 * ============================================================================
 *  GNU General Public License v3 (GPLv3)
 * ============================================================================
 *
 *  FireOptimizer  - FireSmasher (firesmasher-c6)
 *  KZOPTIMIZER    - Kaizen (arthurcpvp-tech)
 *  Full version  : 1.0.0+1.1.3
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
 *
 *  Private | Personal Use
 * ============================================================================
 */


package dev.firesmasher.fireoptimizer.features;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import dev.firesmasher.fireoptimizer.util.Sched;

/**
 * Detects armor stand lag machines: many stands crammed into one block, or a chunk full of them, often moved
 * around by bubble columns (soul sand / magma + water), slime / honey blocks or pistons.
 * Detection raises the normal lag machine alert. Optionally the surplus stands in a crammed block are removed
 * (their gear and one armor stand item per block are dropped). New stands can also be refused in a full block.
 */
final class ArmorStandGuard implements Listener {
   private static final String BASE = "fireoptimizer.armor-stand-guard.";
   private final FireOptimizer plugin;
   private Sched.Handle task;
   private boolean enabled;
   private int maxPerBlock;
   private int maxPerChunk;
   private int minInChunk;
   private int chunksPerTick;
   private boolean detectPushers;
   private boolean onlyWithPusher;
   private boolean preventSpawn;
   private boolean alert;
   private boolean trim;
   private int keepPerBlock;
   private int maxRemovalsPerRun;
   private boolean dropItems;
   private boolean skipNamed;
   private boolean skipMarkers;
   private long alertCooldownMs;
   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   private final java.util.ArrayDeque<Chunk> queue = new java.util.ArrayDeque<>();
   private final Map<String, Long> alerted = new java.util.concurrent.ConcurrentHashMap<>();
   private int idleTicks;
   private int intervalTicks;
   private int removedThisRun;

   ArmorStandGuard(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      this.stop();
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      this.enabled = cfg.getBoolean(BASE + "enabled", true);
      if (!this.enabled) {
         return;
      }

      this.maxPerBlock = Math.max(2, cfg.getInt(BASE + "max-per-block", 4));
      this.maxPerChunk = Math.max(4, cfg.getInt(BASE + "max-per-chunk", 64));
      this.minInChunk = Math.max(2, cfg.getInt(BASE + "min-stands-in-chunk", 6));
      this.chunksPerTick = Math.max(1, Math.min(64, cfg.getInt(BASE + "chunks-per-tick", 4)));
      this.intervalTicks = Math.max(20, cfg.getInt(BASE + "interval-seconds", 10) * 20);
      this.detectPushers = cfg.getBoolean(BASE + "detect-pushers", true);
      this.onlyWithPusher = cfg.getBoolean(BASE + "only-flag-with-pusher", false);
      this.preventSpawn = cfg.getBoolean(BASE + "prevent-spawn-in-crammed-block", true);
      String action = cfg.getString(BASE + "action", "ALERT").toUpperCase(Locale.ROOT);
      this.alert = action.equals("ALERT") || action.equals("ALERT_TRIM");
      this.trim = action.equals("TRIM") || action.equals("ALERT_TRIM");
      this.keepPerBlock = Math.max(1, cfg.getInt(BASE + "trim.keep-per-block", 2));
      this.maxRemovalsPerRun = Math.max(1, cfg.getInt(BASE + "trim.max-removals-per-run", 200));
      this.dropItems = cfg.getBoolean(BASE + "trim.drop-items", true);
      this.skipNamed = cfg.getBoolean(BASE + "skip-named", true);
      this.skipMarkers = cfg.getBoolean(BASE + "skip-markers", true);
      this.alertCooldownMs = Math.max(5L, cfg.getLong(BASE + "alert-cooldown-seconds", 60L)) * 1000L;
      this.disabledWorlds.clear();
      cfg.getStringList(BASE + "disabled-worlds").forEach(w -> this.disabledWorlds.add(w.toLowerCase(Locale.ROOT)));
      this.idleTicks = 0;
      this.task = Sched.timer(this.plugin, this::tick, 200L, 1L);
   }

   void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.queue.clear();
      this.alerted.clear();
   }

   // ------------------------------------------------------------------ scanning

   private void tick() {
      if (this.queue.isEmpty()) {
         if (++this.idleTicks < this.intervalTicks) {
            return;
         }

         this.idleTicks = 0;
         this.removedThisRun = 0;
         for (World world : Bukkit.getWorlds()) {
            if (!world.getPlayers().isEmpty() && !this.disabledWorlds.contains(world.getName())) {
               for (Chunk chunk : world.getLoadedChunks()) {
                  this.queue.add(chunk);
               }
            }
         }
      }

      long start = System.nanoTime();
      for (int i = 0; i < this.chunksPerTick && !this.queue.isEmpty(); i++) {
         Chunk chunk = this.queue.poll();
         if (Sched.FOLIA) {
            Sched.region(this.plugin, chunk.getWorld(), chunk.getX(), chunk.getZ(), () -> {
               if (chunk.isLoaded() && chunk.isEntitiesLoaded()) {
                  this.scan(chunk);
               }
            });
         } else if (chunk.isLoaded() && chunk.isEntitiesLoaded()) {
            this.scan(chunk);
         }

         // Hard cap on the time spent here per tick (2 ms) so this can never spike MSPT.
         if (System.nanoTime() - start > 2_000_000L) {
            break;
         }
      }
   }

   private void scan(Chunk chunk) {
      Entity[] entities = chunk.getEntities();
      if (entities.length < this.minInChunk) {
         return;
      }

      List<ArmorStand> stands = new ArrayList<>();
      for (Entity entity : entities) {
         if (entity instanceof ArmorStand stand && stand.isValid()) {
            stands.add(stand);
         }
      }

      if (stands.size() < this.minInChunk) {
         return;
      }

      Map<Long, List<ArmorStand>> cells = new HashMap<>();
      for (ArmorStand stand : stands) {
         Location at = stand.getLocation();
         cells.computeIfAbsent(cellKey(at.getBlockX(), at.getBlockY(), at.getBlockZ()), k -> new ArrayList<>()).add(stand);
      }

      List<ArmorStand> worst = null;
      for (List<ArmorStand> cell : cells.values()) {
         if (cell.size() >= this.maxPerBlock && (worst == null || cell.size() > worst.size())) {
            worst = cell;
         }
      }

      boolean chunkFull = stands.size() >= this.maxPerChunk;
      if (worst == null && !chunkFull) {
         return;
      }

      ArmorStand sample = worst != null ? worst.get(0) : stands.get(0);
      Location where = sample.getLocation();
      String pusher = this.detectPushers ? this.findPusher(where) : null;
      if (this.onlyWithPusher && pusher == null && !chunkFull) {
         return;
      }

      StringBuilder reason = new StringBuilder("Armor stand cramming: ");
      if (worst != null) {
         reason.append(worst.size()).append(" stands in one block");
         if (chunkFull) {
            reason.append(", ").append(stands.size()).append(" in the chunk");
         }
      } else {
         reason.append(stands.size()).append(" stands in one chunk");
      }

      if (pusher != null) {
         reason.append(" | moved by ").append(pusher);
      }

      if (this.alert) {
         this.raise(chunk, where, reason.toString());
      }

      if (this.trim) {
         this.trim(cells);
      }
   }

   private void raise(Chunk chunk, Location where, String reason) {
      String id = "armorstand-" + chunk.getWorld().getName() + "-" + chunk.getX() + "-" + chunk.getZ();
      long now = System.currentTimeMillis();
      this.alerted.values().removeIf(at -> now - at > this.alertCooldownMs * 3L);
      Long last = this.alerted.get(id);
      if (last != null && now - last < this.alertCooldownMs) {
         return;
      }

      this.alerted.put(id, now);
      String hint = this.nearestPlayer(where);
      String line = "Armor stand lag machine at " + where.getWorld().getName() + " " + where.getBlockX() + ", " + where.getBlockY() + ", "
         + where.getBlockZ() + " | " + reason + (hint == null ? "" : " | nearest player: " + hint)
         + (this.trim ? " | surplus removed" : "");
      this.plugin.getLogger().warning(line);
      FileConfiguration settings = this.plugin.getSettings();
      if (!settings.getBoolean("notifications.enabled", true) || !settings.getBoolean("notifications.detection-alerts", true)) {
         return;
      }

      Component message = Component.text("[FireOptimizer] ", NamedTextColor.GOLD).append(Component.text(line, NamedTextColor.RED));
      String permission = settings.getString("notifications.alert-permission", "fireoptimizer.alerts");
      boolean everyone = settings.getBoolean("notifications.types.broadcast", false);
      for (Player player : Bukkit.getOnlinePlayers()) {
         if (everyone || player.hasPermission(permission)) {
            player.sendMessage(message);
         }
      }
   }

   // ------------------------------------------------------------------ pushers

   /** Looks for what moves stands around: bubble columns, sticky blocks, pistons. Returns a short label or null. */
   private String findPusher(Location at) {
      World world = at.getWorld();
      int x = at.getBlockX();
      int y = at.getBlockY();
      int z = at.getBlockZ();
      boolean bubble = false;
      boolean soul = false;
      boolean magma = false;
      boolean sticky = false;
      boolean piston = false;
      for (int dy = 1; dy >= -8; dy--) {
         Material m = this.type(world, x, y + dy, z);
         if (m == null) {
            continue;
         }

         switch (m) {
            case BUBBLE_COLUMN -> bubble = true;
            case SOUL_SAND -> soul = true;
            case MAGMA_BLOCK -> magma = true;
            default -> {
            }
         }
      }

      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            for (int dy = -2; dy <= 2; dy++) {
               Material m = this.type(world, x + dx, y + dy, z + dz);
               if (m == null) {
                  continue;
               }

               switch (m) {
                  case SLIME_BLOCK, HONEY_BLOCK -> sticky = true;
                  case PISTON, STICKY_PISTON, PISTON_HEAD, MOVING_PISTON -> piston = true;
                  default -> {
                  }
               }
            }
         }
      }

      List<String> parts = new ArrayList<>();
      if (bubble || ((soul || magma) && this.type(world, x, y, z) == Material.WATER)) {
         parts.add((soul ? "soul sand" : magma ? "magma" : "bubble column") + " + water");
      }

      if (sticky) {
         parts.add("slime/honey");
      }

      if (piston) {
         parts.add("pistons");
      }

      return parts.isEmpty() ? null : String.join(", ", parts);
   }

   /** Block type at a position, or null when its chunk is not loaded (never loads chunks). */
   private Material type(World world, int x, int y, int z) {
      if (y < world.getMinHeight() || y >= world.getMaxHeight() || !world.isChunkLoaded(x >> 4, z >> 4)) {
         return null;
      }

      return world.getBlockAt(x, y, z).getType();
   }

   // ------------------------------------------------------------------ trimming

   private void trim(Map<Long, List<ArmorStand>> cells) {
      for (List<ArmorStand> cell : cells.values()) {
         if (cell.size() <= this.keepPerBlock || cell.size() < this.maxPerBlock) {
            continue;
         }

         // Newest stands go first, the oldest ones stay.
         List<ArmorStand> sorted = new ArrayList<>(cell);
         sorted.sort(Comparator.comparingInt(Entity::getTicksLived));
         int removable = sorted.size() - this.keepPerBlock;
         int removed = 0;
         Location drop = sorted.get(0).getLocation();
         for (ArmorStand stand : sorted) {
            if (removed >= removable || this.removedThisRun >= this.maxRemovalsPerRun) {
               break;
            }

            if (!this.removable(stand)) {
               continue;
            }

            if (this.dropItems) {
               this.dropGear(stand);
            }

            stand.remove();
            removed++;
            this.removedThisRun++;
         }

         if (this.dropItems && removed > 0) {
            drop.getWorld().dropItem(drop, new ItemStack(Material.ARMOR_STAND, Math.min(removed, 64)));
         }
      }
   }

   private boolean removable(ArmorStand stand) {
      if (this.skipNamed && stand.customName() != null) {
         return false;
      }

      return !(this.skipMarkers && stand.isMarker());
   }

   private void dropGear(ArmorStand stand) {
      for (EquipmentSlot slot : EquipmentSlot.values()) {
         try {
            ItemStack item = stand.getEquipment().getItem(slot);
            if (item != null && item.getType() != Material.AIR) {
               stand.getWorld().dropItemNaturally(stand.getLocation(), item.clone());
            }
         } catch (IllegalArgumentException ignored) {
            // slot not supported by armor stands
         }
      }
   }

   // ------------------------------------------------------------------ spawn guard

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onSpawn(EntitySpawnEvent event) {
      if (event.getEntity() instanceof ArmorStand stand && this.crammed(stand, event.getLocation())) {
         event.setCancelled(true);
      }
   }

   /** Living entities (armor stands included) fire their own spawn event type. */
   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onCreatureSpawn(CreatureSpawnEvent event) {
      if (event.getEntity() instanceof ArmorStand stand && this.crammed(stand, event.getLocation())) {
         event.setCancelled(true);
      }
   }

   private boolean crammed(ArmorStand spawned, Location at) {
      if (!this.enabled || !this.preventSpawn) {
         return false;
      }

      World world = at.getWorld();
      if (world == null || this.disabledWorlds.contains(world.getName())) {
         return false;
      }

      int count = 0;
      for (ArmorStand other : world.getNearbyEntitiesByType(ArmorStand.class, at, 1.0)) {
         if (other == spawned || !other.isValid()) {
            continue;
         }

         Location l = other.getLocation();
         if (l.getBlockX() == at.getBlockX() && l.getBlockY() == at.getBlockY() && l.getBlockZ() == at.getBlockZ()) {
            count++;
         }
      }

      return count >= this.maxPerBlock;
   }

   // ------------------------------------------------------------------ helpers

   private String nearestPlayer(Location at) {
      double best = 64.0 * 64.0;
      String name = null;
      for (Player player : at.getWorld().getPlayers()) {
         double d = player.getLocation().distanceSquared(at);
         if (d < best) {
            best = d;
            name = player.getName();
         }
      }

      return name;
   }

   private static long cellKey(int x, int y, int z) {
      return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFFL);
   }
}
