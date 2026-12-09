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

package dev.firesmasher.fireoptimizer.monitor;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.util.EntityUtils;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.World;

public final class EntityMonitor {
   private final FireOptimizer plugin;
   private final Map<String, PerformanceData.WorldPerformance> cache = new HashMap<>();
   private int nextWorldIndex;
   private long nextScanTime;

   public EntityMonitor(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public Map<String, PerformanceData.WorldPerformance> sampleWorlds() {
      List<World> worlds = Bukkit.getWorlds();
      this.cache.keySet().removeIf(name -> worlds.stream().noneMatch(worldx -> worldx.getName().equals(name)));
      long now = System.currentTimeMillis();
      if (!worlds.isEmpty() && now >= this.nextScanTime) {
         if (this.nextWorldIndex >= worlds.size()) {
            this.nextWorldIndex = 0;
         }

         World world = worlds.get(this.nextWorldIndex++);
         EntityUtils.Counts counts = EntityUtils.count(world);
         this.cache
            .put(
               world.getName(),
               new PerformanceData.WorldPerformance(
                  dev.firesmasher.fireoptimizer.util.ChunkUtils.loadedChunks(world), counts.total(), counts.living(), counts.items(), counts.mobs(), counts.villagers(), counts.projectiles()
               )
            );
         long configuredInterval = Math.max(1L, this.plugin.getSettings().getLong("performance.world-scan-interval-seconds", 30L)) * 1000L;
         long interval = Math.max(1000L, (long)(configuredInterval / this.plugin.getAutoOptimizationManager().workScale()));
         this.nextScanTime = now + interval;
      }

      return Map.copyOf(new LinkedHashMap<>(this.cache));
   }
}
