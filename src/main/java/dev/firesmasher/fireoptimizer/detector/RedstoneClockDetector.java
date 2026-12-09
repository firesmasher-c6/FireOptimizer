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

package dev.firesmasher.fireoptimizer.detector;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

public final class RedstoneClockDetector {
   public boolean detects(List<Block> components) {
      long repeaters = count(components, Material.REPEATER);
      long comparators = count(components, Material.COMPARATOR);
      long wires = count(components, Material.REDSTONE_WIRE);
      long torches = count(components, Material.REDSTONE_TORCH) + count(components, Material.REDSTONE_WALL_TORCH);
      boolean timingComponents = repeaters >= 2L || comparators >= 2L || torches >= 2L;
      return timingComponents && wires >= 2L && hasPhysicalLoop(components);
   }

   static long count(List<Block> blocks, Material material) {
      return blocks.stream().filter(block -> block.getType() == material).count();
   }

   static boolean hasPhysicalLoop(List<Block> blocks) {
      Set<RedstoneClockDetector.Position> positions = new HashSet<>();

      for (Block block : blocks) {
         positions.add(new RedstoneClockDetector.Position(block.getX(), block.getY(), block.getZ()));
      }

      int directedEdges = 0;

      for (Block block : blocks) {
         for (BlockFace face : new BlockFace[]{BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
            if (positions.contains(
               new RedstoneClockDetector.Position(block.getX() + face.getModX(), block.getY() + face.getModY(), block.getZ() + face.getModZ())
            )) {
               directedEdges++;
            }
         }
      }

      return directedEdges / 2 >= positions.size();
   }

   private record Position(int x, int y, int z) {
   }
}
