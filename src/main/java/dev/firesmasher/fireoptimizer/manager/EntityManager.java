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

package dev.firesmasher.fireoptimizer.manager;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.detector.EntityDetector;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.monitor.EntityMonitor;
import java.util.Map;
import org.bukkit.Location;

public final class EntityManager {
   private final FireOptimizer plugin;
   private final EntityMonitor monitor;
   private final EntityDetector detector;
   private Map<String, PerformanceData.WorldPerformance> latest = Map.of();

   public EntityManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.detector = new EntityDetector(plugin);
      this.monitor = new EntityMonitor(plugin);
   }

   public Map<String, PerformanceData.WorldPerformance> scan() {
      this.latest = this.monitor.sampleWorlds();
      return this.latest;
   }

   public Map<String, PerformanceData.WorldPerformance> latest() {
      return this.latest;
   }

   public Map<String, Integer> overloadedMobWorlds() {
      int limit = Math.max(1, this.plugin.getSettings().getInt("entity-governor.limits.mobs-per-world", 500));
      return this.detector.excessiveMobWorlds(this.latest, limit);
   }

   public Map<String, Integer> itemHeavyWorlds() {
      int limit = Math.max(1, this.plugin.getSettings().getInt("entity-governor.limits.items-per-world", 300));
      return this.detector.excessiveItemWorlds(this.latest, limit);
   }

   public void recordItemSpawn(Location location) {
      this.detector.recordItemSpawn(location);
   }

   public Map<String, Integer> hotItemChunks() {
      return this.detector.hotItemChunks();
   }

   public EntityDetector detector() {
      return this.detector;
   }
}
