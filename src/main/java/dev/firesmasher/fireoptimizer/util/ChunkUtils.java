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

package dev.firesmasher.fireoptimizer.util;

import org.bukkit.World;

public final class ChunkUtils {
   private ChunkUtils() {
   }

   public static int loadedChunks(World world) {
      return Sched.FOLIA ? world.getChunkCount() : world.getLoadedChunks().length;
   }

   public static int chunkCoordinate(int blockCoordinate) {
      return blockCoordinate >> 4;
   }

   private static final java.util.concurrent.ConcurrentHashMap<java.util.UUID, String> WORLD_PREFIX = new java.util.concurrent.ConcurrentHashMap<>();

   /** UUID.toString() allocates; cache it once per world. */
   public static String worldPrefix(java.util.UUID id) {
      String prefix = WORLD_PREFIX.get(id);
      if (prefix == null) {
         prefix = id.toString();
         WORLD_PREFIX.put(id, prefix);
      }

      return prefix;
   }

   public static String key(World world, int chunkX, int chunkZ) {
      return worldPrefix(world.getUID()) + ":" + chunkX + ":" + chunkZ;
   }
}
