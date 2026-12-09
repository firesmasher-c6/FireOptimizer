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
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import dev.firesmasher.fireoptimizer.util.Sched;

/**
 * Smarter ClearLag: instead of wiping the whole server on a timer, it watches for chunks with a lot of scattered dropped items.
 * When one is found, everyone near it gets an actionbar countdown, then only that chunk's dropped items are removed.
 * Can be switched off globally, per world, or per region (cuboid or WorldGuard region).
 */
final class SmartClear implements Listener {
   private record ChunkKey(UUID world, int x, int z) {
   }

   private record Cuboid(String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
      boolean contains(Location l) {
         return l.getWorld().getName().equals(this.world)
            && l.getBlockX() >= this.minX && l.getBlockX() <= this.maxX
            && l.getBlockY() >= this.minY && l.getBlockY() <= this.maxY
            && l.getBlockZ() >= this.minZ && l.getBlockZ() <= this.maxZ;
      }
   }

   private static final class Pending {
      private int remaining;
      private int items;

      private Pending(int remaining, int items) {
         this.remaining = remaining;
         this.items = items;
      }
   }

   private final FireOptimizer plugin;
   private Sched.Handle scanTask;
   private Sched.Handle tickTask;
   private final Map<ChunkKey, Pending> pending = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<ChunkKey, Long> cooldown = new java.util.concurrent.ConcurrentHashMap<>();
   /** Cheap running estimate of dropped items per chunk, updated on spawn and re-synced whenever a chunk is actually inspected. */
   private final Map<ChunkKey, Integer> estimate = new java.util.concurrent.ConcurrentHashMap<>();
   private final Set<ChunkKey> toCheck = java.util.concurrent.ConcurrentHashMap.newKeySet();
   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   private final List<Cuboid> cuboids = new ArrayList<>();
   private final Set<String> wgRegions = new HashSet<>();
   private final Set<Material> keepMaterials = EnumSet.noneOf(Material.class);

   private boolean enabled;
   private int threshold;
   private int countdown;
   private int radius;
   private int cooldownTicks;
   private int minAgeTicks;
   private int cancelBelow;
   private int maxRemovals;
   private boolean keepNamed;
   private boolean keepEnchanted;
   private boolean keepShulkers;
   private long cleared;

   private boolean wgFailed;
   private final Map<Long, Boolean> wgMemo = new java.util.concurrent.ConcurrentHashMap<>();
   private Object wgQuery;
   private Method wgApplicable;
   private Method wgAdapt;
   private Method wgGetRegions;
   private Method wgGetId;

   SmartClear(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      this.stop();
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      String b = "smart-clear.";
      this.enabled = cfg.getBoolean(b + "enabled", false);
      if (!this.enabled) {
         return;
      }

      this.threshold = Math.max(5, cfg.getInt(b + "item-threshold", 150));
      this.countdown = Math.max(3, Math.min(120, cfg.getInt(b + "countdown-seconds", 10)));
      this.radius = Math.max(0, cfg.getInt(b + "notify-radius-chunks", 3));
      this.cooldownTicks = Math.max(0, cfg.getInt(b + "cooldown-seconds", 60)) * 20;
      this.minAgeTicks = Math.max(0, cfg.getInt(b + "minimum-item-age-seconds", 5)) * 20;
      this.cancelBelow = Math.max(0, Math.min(100, cfg.getInt(b + "cancel-if-below-percent", 50)));
      this.maxRemovals = Math.max(10, cfg.getInt(b + "max-removals-per-chunk", 2000));
      this.keepNamed = cfg.getBoolean(b + "keep.named-items", true);
      this.keepEnchanted = cfg.getBoolean(b + "keep.enchanted-items", true);
      this.keepShulkers = cfg.getBoolean(b + "keep.shulker-boxes", true);
      this.keepMaterials.clear();
      for (String name : cfg.getStringList(b + "keep.materials")) {
         Material material = Material.matchMaterial(name);
         if (material != null) {
            this.keepMaterials.add(material);
         } else {
            this.plugin.getLogger().warning("smart-clear: unknown material '" + name + "' in keep.materials");
         }
      }

      this.disabledWorlds.clear();
      cfg.getStringList(b + "disabled-worlds").forEach(w -> this.disabledWorlds.add(w.toLowerCase(Locale.ROOT)));
      this.cuboids.clear();
      this.wgRegions.clear();
      for (String value : cfg.getStringList(b + "disabled-regions")) {
         if (value.toLowerCase(Locale.ROOT).startsWith("wg:")) {
            this.wgRegions.add(value.substring(3).trim().toLowerCase(Locale.ROOT));
            continue;
         }

         try {
            String[] parts = value.split(":", 2);
            String[] bounds = parts[1].split("\\|", 2);
            int[] a = coords(bounds[0]);
            int[] c = coords(bounds[1]);
            this.cuboids.add(new Cuboid(parts[0], Math.min(a[0], c[0]), Math.min(a[1], c[1]), Math.min(a[2], c[2]),
               Math.max(a[0], c[0]), Math.max(a[1], c[1]), Math.max(a[2], c[2])));
         } catch (RuntimeException exception) {
            this.plugin.getLogger().warning("smart-clear: invalid region '" + value + "'; expected world:minX,minY,minZ|maxX,maxY,maxZ or wg:regionName.");
         }
      }

      long scan = Math.max(1L, cfg.getLong(b + "scan-interval-seconds", 5L)) * 20L;
      this.scanTask = Sched.timer(this.plugin, this::scan, 100L, scan);
      this.tickTask = Sched.timer(this.plugin, this::tick, 120L, 20L);
   }

   void stop() {
      if (this.scanTask != null) {
         this.scanTask.cancel();
         this.scanTask = null;
      }

      if (this.tickTask != null) {
         this.tickTask.cancel();
         this.tickTask = null;
      }

      this.pending.clear();
      this.cooldown.clear();
      this.estimate.clear();
      this.toCheck.clear();
   }

   long cleared() {
      return this.cleared;
   }

   private static int[] coords(String value) {
      String[] p = value.split(",");
      return new int[]{Integer.parseInt(p[0].trim()), Integer.parseInt(p[1].trim()), Integer.parseInt(p[2].trim())};
   }

   // ---- Detection ----

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onItemSpawn(ItemSpawnEvent event) {
      if (!this.enabled) {
         return;
      }

      Location l = event.getLocation();
      World world = l.getWorld();
      if (this.disabledWorlds.contains(world.getName())) {
         return;
      }

      ChunkKey key = new ChunkKey(world.getUID(), l.getBlockX() >> 4, l.getBlockZ() >> 4);
      if (this.estimate.merge(key, 1, Integer::sum) >= this.threshold) {
         this.toCheck.add(key);
      }
   }

   @EventHandler
   public void onChunkUnload(ChunkUnloadEvent event) {
      if (this.enabled) {
         ChunkKey key = new ChunkKey(event.getWorld().getUID(), event.getChunk().getX(), event.getChunk().getZ());
         this.estimate.remove(key);
         this.toCheck.remove(key);
      }
   }

   /** Only chunks whose spawn estimate reached the threshold are inspected; everything else costs nothing. */
   private void scan() {
      if (this.toCheck.isEmpty()) {
         return;
      }

      long now = Sched.tick();
      this.cooldown.values().removeIf(until -> until <= now);
      for (ChunkKey key : new ArrayList<>(this.toCheck)) {
         this.toCheck.remove(key);
         World world = Bukkit.getWorld(key.world());
         if (world == null) {
            this.estimate.remove(key);
            continue;
         }

         Sched.region(this.plugin, world, key.x(), key.z(), () -> this.scanKey(world, key));
      }
   }

   private void scanKey(World world, ChunkKey key) {
      if (!world.isChunkLoaded(key.x(), key.z())) {
         this.estimate.remove(key);
         return;
      }

      if (this.pending.containsKey(key) || this.cooldown.containsKey(key)) {
         this.estimate.put(key, 0);
         return;
      }

      int actual = 0;
      for (Entity entity : world.getChunkAt(key.x(), key.z()).getEntities()) {
         if (entity instanceof Item) {
            actual++;
         }
      }

      this.estimate.put(key, actual);
      if (actual < this.threshold) {
         return;
      }

      int eligible = this.eligible(world, key).size();
      if (eligible >= this.threshold) {
         this.pending.put(key, new Pending(this.countdown, eligible));
      }
   }

   /** Items in the chunk that may be removed: old enough, not on the keep list, and not inside a disabled region. */
   private List<Item> eligible(World world, ChunkKey key) {
      if (!Sched.FOLIA) {
         this.wgMemo.clear();
      }
      List<Item> result = new ArrayList<>();
      if (!world.isChunkLoaded(key.x(), key.z())) {
         return result;
      }

      for (Entity entity : world.getChunkAt(key.x(), key.z()).getEntities()) {
         if (entity instanceof Item item && this.removable(item)) {
            result.add(item);
         }
      }

      return result;
   }

   private boolean removable(Item item) {
      if (item.getTicksLived() < this.minAgeTicks) {
         return false;
      }

      ItemStack stack = item.getItemStack();
      Material type = stack.getType();
      if (this.keepMaterials.contains(type) || (this.keepShulkers && Tag.SHULKER_BOXES.isTagged(type))) {
         return false;
      }

      if ((this.keepNamed || this.keepEnchanted) && stack.hasItemMeta()) {
         ItemMeta meta = stack.getItemMeta();
         if (meta != null && ((this.keepNamed && meta.hasCustomName()) || (this.keepEnchanted && meta.hasEnchants()))) {
            return false;
         }
      }

      return !this.inDisabledRegion(item.getLocation());
   }

   private boolean inDisabledRegion(Location location) {
      for (Cuboid cuboid : this.cuboids) {
         if (cuboid.contains(location)) {
            return true;
         }
      }

      return !this.wgRegions.isEmpty() && this.worldGuardMatch(location);
   }

   private boolean worldGuardMatch(Location location) {
      if (this.wgFailed || this.plugin.getServer().getPluginManager().getPlugin("WorldGuard") == null) {
         return false;
      }

      long memoKey = ((long)location.getBlockX() & 0x3FFFFFFL) << 38 | ((long)location.getBlockZ() & 0x3FFFFFFL) << 12 | ((long)location.getBlockY() & 0xFFFL);
      Boolean known = this.wgMemo.get(memoKey);
      if (known != null) {
         return known;
      }

      try {
         ClassLoader loader = this.plugin.getClass().getClassLoader();
         if (this.wgQuery == null) {
            // Resolve the reflection handles once instead of on every item.
            Class<?> worldGuard = Class.forName("com.sk89q.worldguard.WorldGuard", false, loader);
            Object instance = worldGuard.getMethod("getInstance").invoke(null);
            Object platform = worldGuard.getMethod("getPlatform").invoke(instance);
            Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            this.wgQuery = container.getClass().getMethod("createQuery").invoke(container);
            this.wgAdapt = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter", false, loader).getMethod("adapt", Location.class);
            this.wgApplicable = this.wgQuery.getClass().getMethod("getApplicableRegions", Class.forName("com.sk89q.worldedit.util.Location", false, loader));
         }

         Object set = this.wgApplicable.invoke(this.wgQuery, this.wgAdapt.invoke(null, location));
         if (this.wgGetRegions == null) {
            this.wgGetRegions = set.getClass().getMethod("getRegions");
         }

         boolean match = false;
         for (Object region : (Collection<?>)this.wgGetRegions.invoke(set)) {
            if (this.wgGetId == null) {
               this.wgGetId = region.getClass().getMethod("getId");
            }

            if (this.wgRegions.contains(String.valueOf(this.wgGetId.invoke(region)).toLowerCase(Locale.ROOT))) {
               match = true;
               break;
            }
         }

         this.wgMemo.put(memoKey, match);
         return match;
      } catch (ReflectiveOperationException | ClassCastException exception) {
         this.wgFailed = true;
         this.plugin.getLogger().warning("smart-clear: WorldGuard region lookup failed; wg: regions are ignored (" + exception.getMessage() + ").");
         return false;
      }
   }

   // ---- Countdown and clearing ----

   private void tick() {
      for (ChunkKey key : new ArrayList<>(this.pending.keySet())) {
         World world = Bukkit.getWorld(key.world());
         if (world == null) {
            this.pending.remove(key);
            continue;
         }

         Sched.region(this.plugin, world, key.x(), key.z(), () -> this.tickKey(world, key));
      }
   }

   private void tickKey(World world, ChunkKey key) {
      Pending p = this.pending.get(key);
      if (p == null) {
         return;
      }

      if (!world.isChunkLoaded(key.x(), key.z())) {
         this.pending.remove(key);
         return;
      }

      if (p.remaining > 0) {
         this.notifyNear(world, key, "smart-clear.countdown", p.remaining, p.items);
         p.remaining--;
         return;
      }

      this.pending.remove(key);
      List<Item> items = this.eligible(world, key);
      if (items.size() * 100 < this.threshold * this.cancelBelow) {
         this.notifyNear(world, key, "smart-clear.cancelled", 0, items.size());
         this.cooldown.put(key, (long)Sched.tick() + (long)this.cooldownTicks);
         return;
      }

      int removed = 0;
      for (Item item : items) {
         if (removed >= this.maxRemovals) {
            break;
         }

         item.remove();
         removed++;
      }

      this.cleared += removed;
      this.cooldown.put(key, (long)Sched.tick() + (long)this.cooldownTicks);
      this.notifyNear(world, key, "smart-clear.cleared", 0, removed);
   }

   private void notifyNear(World world, ChunkKey key, String path, int seconds, int items) {
      net.kyori.adventure.text.Component message = null;
      for (Player player : world.getPlayers()) {
         Location l = player.getLocation();
         if (Math.abs((l.getBlockX() >> 4) - key.x()) <= this.radius && Math.abs((l.getBlockZ() >> 4) - key.z()) <= this.radius) {
            if (message == null) {
               message = this.plugin.getMessageManager().component(path,
                  Map.of("seconds", seconds, "items", items, "x", key.x() * 16 + 8, "z", key.z() * 16 + 8, "world", world.getName()));
            }

            player.sendActionBar(message);
         }
      }
   }
}
