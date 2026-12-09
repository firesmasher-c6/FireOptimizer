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

package dev.firesmasher.fireoptimizer.model;

import java.util.Objects;

public record ChunkData(String world, int chunkX, int chunkZ, int blockX, int blockY, int blockZ, String activityType, int activityCount, long lastActivityAt) {
   public ChunkData {
      Objects.requireNonNull(world, "world");
      Objects.requireNonNull(activityType, "activityType");
      if (activityCount < 0) {
         throw new IllegalArgumentException("activityCount cannot be negative");
      }
   }

   public static ChunkData from(String world, int blockX, int blockY, int blockZ, String activityType, int count, long timestamp) {
      return new ChunkData(world, blockX >> 4, blockZ >> 4, blockX, blockY, blockZ, activityType, count, timestamp);
   }
}
