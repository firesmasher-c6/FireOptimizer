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

package dev.firesmasher.fireoptimizer.listener;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;

public final class EntityListener implements Listener {
   private final FireOptimizer plugin;

   public EntityListener(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onItemSpawn(EntitySpawnEvent event) {
      this.plugin.getLagDetectionManager().recordActivity("entity-activity", event.getLocation());
      if (event.getEntity() instanceof Item) {
         this.plugin.getStatisticsManager().recordItemSpawn();
         this.plugin.getLagDetectionManager().recordItemSpawn(event.getLocation());
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void onCreatureSpawn(CreatureSpawnEvent event) {
      if (event.getSpawnReason() == SpawnReason.NATURAL) {
         if (!this.plugin.getEntityOptimizer().allowNaturalMobSpawn(event.getLocation())) {
            event.setCancelled(true);
            this.plugin.getStatisticsManager().recordSpawnBlocked();
         }
      }
   }
}
