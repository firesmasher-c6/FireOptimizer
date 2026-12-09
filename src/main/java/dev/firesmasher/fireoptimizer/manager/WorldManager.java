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

import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.util.Map;
import java.util.Map.Entry;
import java.util.stream.Collectors;

public final class WorldManager {
   private final EntityManager entities;
   private final ChunkManager chunks;

   public WorldManager(EntityManager entities, ChunkManager chunks) {
      this.entities = entities;
      this.chunks = chunks;
   }

   public Map<String, WorldManager.WorldSummary> summary() {
      Map<String, Integer> loaded = this.chunks.loadedByWorld();
      return this.entities
         .latest()
         .entrySet()
         .stream()
         .collect(
            Collectors.toUnmodifiableMap(
               Entry::getKey,
               entry -> {
                  PerformanceData.WorldPerformance world = entry.getValue();
                  return new WorldManager.WorldSummary(
                     loaded.getOrDefault(entry.getKey(), world.loadedChunks()), world.entities(), world.items(), world.mobs(), world.villagers()
                  );
               }
            )
         );
   }

   public record WorldSummary(int loadedChunks, int entities, int items, int mobs, int villagers) {
   }
}
