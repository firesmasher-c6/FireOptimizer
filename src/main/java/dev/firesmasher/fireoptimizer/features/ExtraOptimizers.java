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
import dev.firesmasher.fireoptimizer.model.OptimizationLevel;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.SpawnerSpawnEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;
import dev.firesmasher.fireoptimizer.util.Sched;

/**
 * Extra opt-in optimizations aimed at lag sources that are not covered by the server software itself. All are reversible
 * and nothing is deleted:
 * <ul>
 *   <li><b>Spawner throttle</b>: spawners stop spawning while too many mobs already stand around them.</li>
 *   <li><b>Villager lobotomizer</b>: villagers fully walled in stop running their AI; they wake up for trading.</li>
 *   <li><b>Vehicle limiter</b>: caps minecarts and boats per chunk.</li>
 *   <li><b>Pearl guard</b>: ender pearls cannot teleport into unloaded chunks (stops chunk-loading lag machines).</li>
 *   <li><b>Decoration limiter</b>: caps armor stands, item frames and paintings per chunk.</li>
 *   <li><b>View distance scaler</b>: lowers every player's send distance while the server is under load.</li>
 *   <li><b>Fire throttle</b>: fire spreads less while the server is under load.</li>
 * </ul>
 */
final class ExtraOptimizers implements Listener {
   private static final String BASE = "fireoptimizer.extras.";

   private final FireOptimizer plugin;
   private Sched.Handle villagerTask;
   private Sched.Handle viewTask;

   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

   private boolean spawnerOn;
   private int spawnerRadius;
   private int spawnerMax;
   private boolean spawnerScale;
   /** Spawner position -> {tick checked, 1 if blocked}; a spawner is re-counted at most once a second. */
   private final Map<Long, long[]> spawnerCache = new java.util.concurrent.ConcurrentHashMap<>();

   private boolean villagerOn;
   private int wakeTicks;
   private final Set<UUID> sleepingVillagers = java.util.concurrent.ConcurrentHashMap.newKeySet();
   private final Map<UUID, Long> awakeUntil = new java.util.concurrent.ConcurrentHashMap<>();

   private boolean vehicleOn;
   private int vehicleMax;

   private boolean pearlOn;
   private boolean pearlOnlyUnderLoad;
   private Component pearlMessage = Component.empty();

   private boolean decoOn;
   private int armorStandMax;
   private int hangingMax;
   private Component decoMessage = Component.empty();

   private boolean viewOn;
   private OptimizationLevel viewLevel = OptimizationLevel.ELEVATED;
   private int viewTarget;
   private final Map<UUID, Integer> originalView = new java.util.concurrent.ConcurrentHashMap<>();

   private boolean fireballOn;
   private long fireballTicks;

   private boolean fireOn;
   private double fireElevated;
   private double fireCritical;

   ExtraOptimizers(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      this.stop();
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      this.disabledWorlds.clear();
      cfg.getStringList(BASE + "disabled-worlds").forEach(w -> this.disabledWorlds.add(w.toLowerCase(Locale.ROOT)));
      MiniMessage mm = MiniMessage.miniMessage();

      this.spawnerOn = cfg.getBoolean(BASE + "spawner-throttle.enabled", false);
      this.spawnerRadius = Math.max(4, cfg.getInt(BASE + "spawner-throttle.radius", 16));
      this.spawnerMax = Math.max(1, cfg.getInt(BASE + "spawner-throttle.max-nearby-mobs", 12));
      this.spawnerScale = cfg.getBoolean(BASE + "spawner-throttle.scale-with-load", true);

      this.villagerOn = cfg.getBoolean(BASE + "villager-lobotomizer.enabled", false);
      this.wakeTicks = Math.max(5, cfg.getInt(BASE + "villager-lobotomizer.wake-seconds", 30)) * 20;
      if (this.villagerOn) {
         long period = Math.max(5L, cfg.getLong(BASE + "villager-lobotomizer.interval-seconds", 10L)) * 20L;
         this.villagerTask = Sched.timer(this.plugin, this::scanVillagers, 100L, period);
      }

      this.vehicleOn = cfg.getBoolean(BASE + "vehicle-limiter.enabled", false);
      this.vehicleMax = Math.max(1, cfg.getInt(BASE + "vehicle-limiter.max-per-chunk", 16));

      this.pearlOn = cfg.getBoolean(BASE + "pearl-guard.enabled", false);
      this.pearlOnlyUnderLoad = cfg.getBoolean(BASE + "pearl-guard.only-under-load", false);
      this.pearlMessage = mm.deserialize(cfg.getString(BASE + "pearl-guard.message", "<red>You cannot pearl into unloaded chunks."));

      this.decoOn = cfg.getBoolean(BASE + "decoration-limiter.enabled", false);
      this.armorStandMax = Math.max(1, cfg.getInt(BASE + "decoration-limiter.max-armor-stands-per-chunk", 32));
      this.hangingMax = Math.max(1, cfg.getInt(BASE + "decoration-limiter.max-item-frames-per-chunk", 48));
      this.decoMessage = mm.deserialize(cfg.getString(BASE + "decoration-limiter.message", "<red>This chunk has too many decorations."));

      this.viewOn = cfg.getBoolean(BASE + "view-distance-scaler.enabled", false);
      this.viewLevel = "CRITICAL".equalsIgnoreCase(cfg.getString(BASE + "view-distance-scaler.trigger-level", "ELEVATED"))
         ? OptimizationLevel.CRITICAL
         : OptimizationLevel.ELEVATED;
      this.viewTarget = Math.max(2, Math.min(32, cfg.getInt(BASE + "view-distance-scaler.send-distance", 6)));
      if (this.viewOn) {
         this.viewTask = Sched.timer(this.plugin, this::tuneView, 100L, 100L);
      }

      this.fireballOn = cfg.getBoolean(BASE + "fireball-cleanup.enabled", true);
      this.fireballTicks = Math.max(3, cfg.getInt(BASE + "fireball-cleanup.max-age-seconds", 15)) * 20L;

      this.fireOn = cfg.getBoolean(BASE + "fire-throttle.enabled", false);
      this.fireElevated = clamp(cfg.getDouble(BASE + "fire-throttle.spread-cancel-chance-elevated", 0.4));
      this.fireCritical = clamp(cfg.getDouble(BASE + "fire-throttle.spread-cancel-chance-critical", 0.85));
   }

   void stop() {
      if (this.villagerTask != null) {
         this.villagerTask.cancel();
         this.villagerTask = null;
      }

      if (this.viewTask != null) {
         this.viewTask.cancel();
         this.viewTask = null;
      }

      for (UUID id : this.sleepingVillagers) {
         if (Bukkit.getEntity(id) instanceof Villager villager) {
            villager.setAware(true);
         }
      }

      this.sleepingVillagers.clear();
      this.awakeUntil.clear();
      this.spawnerCache.clear();
      this.restoreView();
   }

   int sleepingVillagers() {
      return this.sleepingVillagers.size();
   }

   private static double clamp(double value) {
      return Math.max(0.0, Math.min(1.0, value));
   }

   private OptimizationLevel level() {
      return this.plugin.getAutoOptimizationManager().level();
   }

   private boolean worldOff(World world) {
      return this.disabledWorlds.contains(world.getName());
   }

   // ---- Spawner throttle ----

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onSpawner(SpawnerSpawnEvent event) {
      if (!this.spawnerOn || this.worldOff(event.getLocation().getWorld())) {
         return;
      }

      int limit = this.spawnerMax;
      if (this.spawnerScale) {
         limit = Math.max(1, (int)Math.round(limit * this.level().activityScale()));
      }

      Location spawn = event.getSpawner() != null ? event.getSpawner().getLocation() : event.getLocation();
      long id = ((long)spawn.getBlockX() & 0x3FFFFFFL) << 38 | ((long)spawn.getBlockZ() & 0x3FFFFFFL) << 12 | ((long)spawn.getBlockY() & 0xFFFL);
      long now = dev.firesmasher.fireoptimizer.util.Sched.tick();
      long[] cached = this.spawnerCache.get(id);
      if (cached != null && now - cached[0] < 20L) {
         if (cached[1] == 1L) {
            event.setCancelled(true);
         }

         return;
      }

      int nearby = event.getLocation().getNearbyLivingEntities(this.spawnerRadius, 8.0, this.spawnerRadius, e -> !(e instanceof Player)).size();
      boolean blocked = nearby >= limit;
      if (this.spawnerCache.size() > 2048) {
         this.spawnerCache.clear();
      }

      this.spawnerCache.put(id, new long[]{now, blocked ? 1L : 0L});
      if (blocked) {
         event.setCancelled(true);
      }
   }

   // ---- Villager lobotomizer ----

   private void scanVillagers() {
      long now = dev.firesmasher.fireoptimizer.util.Sched.tick();
      for (World world : Bukkit.getWorlds()) {
         if (this.worldOff(world) || world.getPlayers().isEmpty()) {
            continue;
         }

         Sched.forEachLoadedChunk(this.plugin, world, chunk -> {
            for (Entity entity : chunk.getEntities()) {
               if (!(entity instanceof Villager villager)) {
                  continue;
               }

               UUID id = villager.getUniqueId();
               Long until = this.awakeUntil.get(id);
               if (until != null && until > now) {
                  continue;
               }

               this.awakeUntil.remove(id);
               boolean trapped = isEnclosed(villager);
               if (trapped && this.sleepingVillagers.add(id)) {
                  villager.setAware(false);
               } else if (!trapped && this.sleepingVillagers.remove(id)) {
                  villager.setAware(true);
               }
            }
         });
      }
   }

   /** True when all four sides of both the feet and head block are solid, so the villager can never walk anywhere. */
   private static boolean isEnclosed(Villager villager) {
      Block feet = villager.getLocation().getBlock();
      Block head = feet.getRelative(BlockFace.UP);
      for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
         if (feet.getRelative(face).isPassable() || head.getRelative(face).isPassable()) {
            return false;
         }
      }

      return true;
   }

   @EventHandler(ignoreCancelled = true)
   public void onVillagerClick(PlayerInteractEntityEvent event) {
      if (this.sleepingVillagers.isEmpty() || !(event.getRightClicked() instanceof Villager villager)) {
         return;
      }

      if (this.sleepingVillagers.remove(villager.getUniqueId())) {
         villager.setAware(true);
         this.awakeUntil.put(villager.getUniqueId(), dev.firesmasher.fireoptimizer.util.Sched.tick() + (long)this.wakeTicks);
      }
   }

   /** A sleeping villager would be saved with its AI off, so wake it before its chunk's entities are written. */
   @EventHandler
   public void onUnload(EntitiesUnloadEvent event) {
      if (this.sleepingVillagers.isEmpty()) {
         return;
      }

      for (Entity entity : event.getEntities()) {
         if (entity instanceof Villager villager && this.sleepingVillagers.remove(villager.getUniqueId())) {
            villager.setAware(true);
         }
      }
   }

   // ---- Vehicle limiter ----

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onVehicle(VehicleCreateEvent event) {
      if (!this.vehicleOn || !(event.getVehicle() instanceof Minecart || event.getVehicle() instanceof Boat)
         || this.worldOff(event.getVehicle().getWorld())) {
         return;
      }

      int count = 0;
      for (Entity entity : event.getVehicle().getChunk().getEntities()) {
         if (entity instanceof Minecart || entity instanceof Boat) {
            count++;
         }
      }

      if (count > this.vehicleMax) {
         event.setCancelled(true);
      }
   }

   // ---- Pearl guard ----

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onPearl(PlayerTeleportEvent event) {
      Location to = event.getTo();
      if (!this.pearlOn || event.getCause() != PlayerTeleportEvent.TeleportCause.ENDER_PEARL || to == null || this.worldOff(to.getWorld())) {
         return;
      }

      if (this.pearlOnlyUnderLoad && this.level() == OptimizationLevel.NORMAL) {
         return;
      }

      if (!to.getWorld().isChunkLoaded(to.getBlockX() >> 4, to.getBlockZ() >> 4)) {
         event.setCancelled(true);
         event.getPlayer().sendMessage(this.pearlMessage);
      }
   }

   // ---- Decoration limiter ----

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onArmorStand(PlayerInteractEvent event) {
      Block clicked = event.getClickedBlock();
      if (!this.decoOn || event.getAction() != Action.RIGHT_CLICK_BLOCK || clicked == null
         || event.getItem() == null || event.getItem().getType() != Material.ARMOR_STAND || this.worldOff(clicked.getWorld())) {
         return;
      }

      Chunk chunk = clicked.getRelative(event.getBlockFace()).getChunk();
      int count = 0;
      for (Entity entity : chunk.getEntities()) {
         if (entity instanceof ArmorStand) {
            count++;
         }
      }

      if (count >= this.armorStandMax) {
         event.setCancelled(true);
         event.getPlayer().sendMessage(this.decoMessage);
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onHanging(HangingPlaceEvent event) {
      if (!this.decoOn || this.worldOff(event.getEntity().getWorld())) {
         return;
      }

      int count = 0;
      for (Entity entity : event.getEntity().getChunk().getEntities()) {
         if (entity instanceof Hanging) {
            count++;
         }
      }

      if (count > this.hangingMax) {
         event.setCancelled(true);
         if (event.getPlayer() != null) {
            event.getPlayer().sendMessage(this.decoMessage);
         }
      }
   }

   // ---- View distance scaler ----

   private void tuneView() {
      OptimizationLevel level = this.level();
      boolean reduce = level != OptimizationLevel.NORMAL && level.ordinal() >= this.viewLevel.ordinal();
      if (!reduce) {
         this.restoreView();
         return;
      }

      for (Player player : Bukkit.getOnlinePlayers()) {
         if (this.worldOff(player.getWorld())) {
            continue;
         }

         Sched.entity(this.plugin, player, () -> {
            int current = player.getSendViewDistance();
            if (current > this.viewTarget) {
               this.originalView.putIfAbsent(player.getUniqueId(), current);
               player.setSendViewDistance(this.viewTarget);
            }
         });
      }
   }

   private void restoreView() {
      if (this.originalView.isEmpty()) {
         return;
      }

      for (Map.Entry<UUID, Integer> entry : this.originalView.entrySet()) {
         Player player = Bukkit.getPlayer(entry.getKey());
         if (player != null) {
            int restore = entry.getValue();
            Sched.entity(this.plugin, player, () -> player.setSendViewDistance(restore));
         }
      }

      this.originalView.clear();
   }

   @EventHandler
   public void onQuit(PlayerQuitEvent event) {
      this.originalView.remove(event.getPlayer().getUniqueId());
   }

   // ---- Fireball cleanup ----

   /** Wither skulls and fireballs that never hit anything keep flying (and keep chunks loaded); remove them after a short lifetime. */
   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onFireballSpawn(EntitySpawnEvent event) {
      if (this.fireballOn && event.getEntity() instanceof Fireball fireball && !this.worldOff(fireball.getWorld())) {
         Sched.later(this.plugin, () -> {
            if (fireball.isValid()) {
               fireball.remove();
            }
         }, this.fireballTicks);
      }
   }

   // ---- Fire throttle ----

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onFire(BlockIgniteEvent event) {
      if (!this.fireOn || event.getCause() != BlockIgniteEvent.IgniteCause.SPREAD || this.worldOff(event.getBlock().getWorld())) {
         return;
      }

      OptimizationLevel level = this.level();
      double chance = switch (level) {
         case NORMAL -> 0.0;
         case ELEVATED -> this.fireElevated;
         case CRITICAL -> this.fireCritical;
      };
      if (chance > 0.0 && ThreadLocalRandom.current().nextDouble() < chance) {
         event.setCancelled(true);
      }
   }
}
