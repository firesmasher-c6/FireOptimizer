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
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import dev.firesmasher.fireoptimizer.util.Sched;

/**
 * Keeps gravity blocks (sand, gravel, concrete powder, anvils, ...) and primed TNT from causing lag spikes.
 * <ul>
 *   <li>Falling blocks: caps how many can be in the air per chunk and per world. A block over the cap is not turned into an
 *   entity yet - it stays where it is and falls on a later physics update, so nothing is deleted.</li>
 *   <li>TNT: after a number of block-breaking explosions in one chunk in one tick, the extra blasts still hurt entities
 *   but stop breaking blocks, which is where the cost is.</li>
 * </ul>
 */
final class GravityOptimizer implements Listener {
   private record ChunkKey(UUID world, int x, int z) {
   }

   private static final class Tracked {
      private final FallingBlock entity;
      private final ChunkKey chunk;
      private final int createdTick;

      private Tracked(FallingBlock entity, ChunkKey chunk, int createdTick) {
         this.entity = entity;
         this.chunk = chunk;
         this.createdTick = createdTick;
      }
   }

   private final FireOptimizer plugin;
   private final Map<UUID, Tracked> tracked = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<ChunkKey, Integer> chunkCounts = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<UUID, Integer> worldCounts = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<ChunkKey, Integer> explosions = new java.util.concurrent.ConcurrentHashMap<>();
   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   private int explosionTick = -1;
   private Sched.Handle pruneTask;
   private boolean enabled;
   private boolean fallingEnabled;
   private int maxPerChunk;
   private int maxPerWorld;
   private boolean fallingOnlyUnderLoad;
   private boolean tntEnabled;
   private int maxExplosions;
   private boolean tntOnlyUnderLoad;
   private long deferred;

   GravityOptimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      String base = "fireoptimizer.gravity-optimizer.";
      this.enabled = cfg.getBoolean(base + "enabled", true);
      this.fallingEnabled = cfg.getBoolean(base + "falling-blocks.enabled", true);
      this.maxPerChunk = Math.max(1, cfg.getInt(base + "falling-blocks.max-per-chunk", 48));
      this.maxPerWorld = Math.max(1, cfg.getInt(base + "falling-blocks.max-per-world", 500));
      this.fallingOnlyUnderLoad = cfg.getBoolean(base + "falling-blocks.only-under-load", false);
      this.tntEnabled = cfg.getBoolean(base + "tnt-explosions.enabled", true);
      this.maxExplosions = Math.max(1, cfg.getInt(base + "tnt-explosions.max-block-explosions-per-chunk-per-tick", 8));
      this.tntOnlyUnderLoad = cfg.getBoolean(base + "tnt-explosions.only-under-load", true);
      this.disabledWorlds.clear();
      cfg.getStringList(base + "disabled-worlds").forEach(world -> this.disabledWorlds.add(world.toLowerCase(Locale.ROOT)));
      this.stop();
      if (this.enabled) {
         this.pruneTask = Sched.timer(this.plugin, this::prune, 10L, 10L);
      }
   }

   void stop() {
      if (this.pruneTask != null) {
         this.pruneTask.cancel();
         this.pruneTask = null;
      }

      this.tracked.clear();
      this.chunkCounts.clear();
      this.worldCounts.clear();
      this.explosions.clear();
   }

   /** How many falling-block spawns have been postponed since the last reload. */
   long deferred() {
      return this.deferred;
   }

   private boolean underLoad() {
      return this.plugin.getAutoOptimizationManager().level() != OptimizationLevel.NORMAL;
   }

   private double scale() {
      return this.plugin.getAutoOptimizationManager().level().activityScale();
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onFallingBlock(EntityChangeBlockEvent event) {
      if (!this.enabled || !this.fallingEnabled || !(event.getEntity() instanceof FallingBlock falling)) {
         return;
      }

      UUID id = falling.getUniqueId();
      boolean spawning = event.getTo().isAir() && event.getBlock().getType() == falling.getBlockData().getMaterial();
      if (!spawning) {
         this.untrack(id);
         return;
      }

      if (this.tracked.containsKey(id) || this.disabledWorlds.contains(event.getBlock().getWorld().getName())) {
         return;
      }

      if (!this.fallingOnlyUnderLoad || this.underLoad()) {
         UUID world = event.getBlock().getWorld().getUID();
         ChunkKey chunk = new ChunkKey(world, event.getBlock().getX() >> 4, event.getBlock().getZ() >> 4);
         double scale = this.fallingOnlyUnderLoad ? 1.0 : this.scale();
         int chunkLimit = Math.max(1, (int)Math.round(this.maxPerChunk * scale));
         int worldLimit = Math.max(1, (int)Math.round(this.maxPerWorld * scale));
         if (this.chunkCounts.getOrDefault(chunk, 0) >= chunkLimit || this.worldCounts.getOrDefault(world, 0) >= worldLimit) {
            // Leave the block in place; the next physics update tries again once some blocks have landed.
            event.setCancelled(true);
            this.deferred++;
            return;
         }
      }

      ChunkKey chunk = new ChunkKey(event.getBlock().getWorld().getUID(), event.getBlock().getX() >> 4, event.getBlock().getZ() >> 4);
      this.tracked.put(id, new Tracked(falling, chunk, dev.firesmasher.fireoptimizer.util.Sched.tick()));
      this.chunkCounts.merge(chunk, 1, Integer::sum);
      this.worldCounts.merge(chunk.world(), 1, Integer::sum);
   }

   private void untrack(UUID id) {
      Tracked removed = this.tracked.remove(id);
      if (removed != null) {
         this.decrement(removed.chunk);
      }
   }

   private void decrement(ChunkKey chunk) {
      this.chunkCounts.computeIfPresent(chunk, (key, value) -> value <= 1 ? null : value - 1);
      this.worldCounts.computeIfPresent(chunk.world(), (key, value) -> value <= 1 ? null : value - 1);
   }

   /** Forgets falling blocks that landed, were removed or never made it into the world. */
   private void prune() {
      int now = dev.firesmasher.fireoptimizer.util.Sched.tick();
      Iterator<Tracked> iterator = this.tracked.values().iterator();
      while (iterator.hasNext()) {
         Tracked entry = iterator.next();
         if (!entry.entity.isValid() && now - entry.createdTick > 2) {
            iterator.remove();
            this.decrement(entry.chunk);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onTntExplode(EntityExplodeEvent event) {
      if (!this.enabled || !this.tntEnabled || !(event.getEntity() instanceof TNTPrimed) || event.blockList().isEmpty()) {
         return;
      }

      if (this.tntOnlyUnderLoad && !this.underLoad()) {
         return;
      }

      if (this.disabledWorlds.contains(event.getLocation().getWorld().getName())) {
         return;
      }

      int tick = dev.firesmasher.fireoptimizer.util.Sched.tick();
      if (tick != this.explosionTick) {
         this.explosionTick = tick;
         this.explosions.clear();
      }

      ChunkKey chunk = new ChunkKey(event.getLocation().getWorld().getUID(), event.getLocation().getBlockX() >> 4, event.getLocation().getBlockZ() >> 4);
      int count = this.explosions.merge(chunk, 1, Integer::sum);
      if (count > this.maxExplosions) {
         event.blockList().clear();
      }
   }
}
