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
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.persistence.PersistentDataType;

/**
 * Compresses primed TNT: TNT that ignites in the same block / spot becomes ONE entity that remembers how many it stands for.
 * When it explodes, the blast radius grows with the stack (capped), so a huge compressed stack costs one entity instead of thousands.
 */
final class TntCompressor implements Listener {
   private final FireOptimizer plugin;
   private final NamespacedKey stackKey;
   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   private boolean enabled;
   private double radius;
   private int maxFuseDifference;
   private int maxStack;
   private double maxRadiusMultiplier;

   TntCompressor(FireOptimizer plugin) {
      this.plugin = plugin;
      this.stackKey = new NamespacedKey(plugin, "tnt-stack");
   }

   void reload() {
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      this.enabled = cfg.getBoolean("fireoptimizer.tnt-compression.enabled", true);
      this.radius = Math.max(0.1D, cfg.getDouble("fireoptimizer.tnt-compression.merge-radius", 1.0D));
      this.maxFuseDifference = Math.max(0, cfg.getInt("fireoptimizer.tnt-compression.max-fuse-difference-ticks", 10));
      this.maxStack = Math.max(2, cfg.getInt("fireoptimizer.tnt-compression.max-stack", 256));
      this.maxRadiusMultiplier = Math.max(1.0D, cfg.getDouble("fireoptimizer.tnt-compression.max-radius-multiplier", 4.0D));
      this.disabledWorlds.clear();
      cfg.getStringList("fireoptimizer.tnt-compression.disabled-worlds").forEach(w -> this.disabledWorlds.add(w.toLowerCase(Locale.ROOT)));
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onSpawn(EntitySpawnEvent event) {
      if (!this.enabled || !(event.getEntity() instanceof TNTPrimed spawned)) {
         return;
      }

      if (this.disabledWorlds.contains(spawned.getWorld().getName())) {
         return;
      }

      int incoming = this.stack(spawned);
      for (TNTPrimed host : spawned.getWorld().getNearbyEntitiesByType(TNTPrimed.class, spawned.getLocation(), this.radius)) {
         if (host.isValid() && Math.abs(host.getFuseTicks() - spawned.getFuseTicks()) <= this.maxFuseDifference) {
            int total = this.stack(host) + incoming;
            if (total <= this.maxStack) {
               host.getPersistentDataContainer().set(this.stackKey, PersistentDataType.INTEGER, total);
               host.setFuseTicks(Math.min(host.getFuseTicks(), spawned.getFuseTicks()));
               event.setCancelled(true);
               return;
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onPrime(ExplosionPrimeEvent event) {
      if (this.enabled && event.getEntity() instanceof TNTPrimed tnt) {
         int stack = this.stack(tnt);
         if (stack > 1) {
            double multiplier = Math.min(this.maxRadiusMultiplier, Math.cbrt(stack));
            event.setRadius((float)(event.getRadius() * multiplier));
         }
      }
   }

   private int stack(TNTPrimed tnt) {
      Integer value = tnt.getPersistentDataContainer().get(this.stackKey, PersistentDataType.INTEGER);
      return value == null ? 1 : Math.max(1, value);
   }
}
