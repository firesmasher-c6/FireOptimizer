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
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Trident;
import dev.firesmasher.fireoptimizer.util.Sched;

/** Removes arrows that have been stuck in a block for a while; tridents and arrows players can still pick up are kept by default. */
final class ArrowCleaner {
   private final FireOptimizer plugin;
   private Sched.Handle task;
   private int maxAgeTicks;
   private boolean removePickupable;
   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

   ArrowCleaner(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      this.stop();
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      if (!cfg.getBoolean("fireoptimizer.arrow-cleanup.enabled", false)) {
         return;
      }

      this.maxAgeTicks = Math.max(10, cfg.getInt("fireoptimizer.arrow-cleanup.max-age-seconds", 60)) * 20;
      this.removePickupable = cfg.getBoolean("fireoptimizer.arrow-cleanup.remove-pickupable", false);
      this.disabledWorlds.clear();
      cfg.getStringList("fireoptimizer.arrow-cleanup.disabled-worlds").forEach(w -> this.disabledWorlds.add(w.toLowerCase(Locale.ROOT)));
      long period = Math.max(5L, cfg.getLong("fireoptimizer.arrow-cleanup.interval-seconds", 30L)) * 20L;
      this.task = Sched.timer(this.plugin, this::sweep, 200L, period);
   }

   void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }

   private void sweep() {
      for (World world : Bukkit.getWorlds()) {
         if (world.getPlayers().isEmpty() || this.disabledWorlds.contains(world.getName())) {
            continue;
         }

         Sched.forEachLoadedChunk(this.plugin, world, chunk -> {
            for (org.bukkit.entity.Entity entity : chunk.getEntities()) {
               if (!(entity instanceof AbstractArrow arrow)) {
                  continue;
               }

               if (arrow instanceof Trident || arrow.customName() != null || !arrow.isInBlock() || arrow.getTicksLived() < this.maxAgeTicks) {
                  continue;
               }

               if (this.removePickupable || arrow.getPickupStatus() != AbstractArrow.PickupStatus.ALLOWED) {
                  arrow.remove();
               }
            }
         });
      }
   }
}
