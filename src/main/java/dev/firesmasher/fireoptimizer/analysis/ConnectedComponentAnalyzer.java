/*
 * ============================================================================
 *  GNU General Public License v3 (GPLv3)
 * ============================================================================
 *
 *  FireOptimizer  - FireSmasher (firesmasher-c6)
 *  KZOPTIMIZER    - Kaizen (arthurcpvp-tech)
 *  Full version  : 1.1.1+1.1.3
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
 * ============================================================================
 */

package dev.firesmasher.fireoptimizer.analysis;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

public final class ConnectedComponentAnalyzer {
   private static final BlockFace[] NEIGHBORS = new BlockFace[]{BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

   public List<Block> analyze(Location origin, int radius, int maxBlocks) {
      if (origin != null && origin.getWorld() != null) {
         World world = origin.getWorld();
         int boundedRadius = Math.max(1, Math.min(32, radius));
         int boundedMaximum = Math.max(1, Math.min(4096, maxBlocks));
         Map<ConnectedComponentAnalyzer.BlockKey, Block> candidates = new HashMap<>();
         int seedRadius = Math.min(4, boundedRadius);

         for (int x = origin.getBlockX() - seedRadius; x <= origin.getBlockX() + seedRadius; x++) {
            for (int y = Math.max(world.getMinHeight(), origin.getBlockY() - seedRadius);
               y <= Math.min(world.getMaxHeight() - 1, origin.getBlockY() + seedRadius);
               y++
            ) {
               for (int z = origin.getBlockZ() - seedRadius; z <= origin.getBlockZ() + seedRadius; z++) {
                  int chunkX = x >> 4;
                  int chunkZ = z >> 4;
                  if (dev.firesmasher.fireoptimizer.util.Sched.readable(world, chunkX, chunkZ)) {
                     Block block = world.getBlockAt(x, y, z);
                     if (isMachineComponent(block.getType())) {
                        candidates.put(ConnectedComponentAnalyzer.BlockKey.of(block), block);
                     }
                  }
               }
            }
         }

         if (candidates.isEmpty()) {
            return List.of();
         }

         Block start = candidates.values()
            .stream()
            .min(
               Comparator.<Block>comparingInt(block -> isStorage(block.getType()) ? 1 : 0)
                  .thenComparingDouble(block -> block.getLocation().distanceSquared(origin))
            )
            .orElseThrow();
         ArrayDeque<Block> queue = new ArrayDeque<>();
         Map<ConnectedComponentAnalyzer.BlockKey, Block> connected = new HashMap<>();
         HashSet<ConnectedComponentAnalyzer.BlockKey> visited = new HashSet<>();
         queue.add(start);

         while (!queue.isEmpty()) {
            Block current = queue.removeFirst();
            ConnectedComponentAnalyzer.BlockKey currentKey = ConnectedComponentAnalyzer.BlockKey.of(current);
            if (visited.add(currentKey)) {
               if (connected.size() >= boundedMaximum) {
                  return List.of();
               }

               if (connected.putIfAbsent(currentKey, current) == null && !isStorage(current.getType())) {
                  for (BlockFace face : NEIGHBORS) {
                     int x = current.getX() + face.getModX();
                     int y = current.getY() + face.getModY();
                     int z = current.getZ() + face.getModZ();
                     if (Math.abs(x - origin.getBlockX()) <= boundedRadius
                        && Math.abs(y - origin.getBlockY()) <= boundedRadius
                        && Math.abs(z - origin.getBlockZ()) <= boundedRadius
                        && y >= world.getMinHeight()
                        && y < world.getMaxHeight()
                        && dev.firesmasher.fireoptimizer.util.Sched.readable(world, x >> 4, z >> 4)) {
                        Block neighbor = world.getBlockAt(x, y, z);
                        if (isMachineComponent(neighbor.getType())) {
                           queue.addLast(neighbor);
                        }
                     }
                  }
               }
            }
         }

         return List.copyOf(connected.values());
      } else {
         return List.of();
      }
   }

   public static boolean isMachineComponent(Material material) {
      return material != Material.REDSTONE_WIRE
            && material != Material.REPEATER
            && material != Material.COMPARATOR
            && material != Material.OBSERVER
            && material != Material.PISTON
            && material != Material.STICKY_PISTON
            && material != Material.HOPPER
            && material != Material.DROPPER
            && material != Material.DISPENSER
            && material != Material.SPAWNER
            && material != Material.TNT
            && material != Material.CRAFTER
            && material != Material.REDSTONE_TORCH
            && material != Material.REDSTONE_WALL_TORCH
            && material != Material.REDSTONE_BLOCK
            && material != Material.LEVER
            && material != Material.TARGET
            && !material.name().endsWith("_BUTTON")
            && !material.name().endsWith("_PRESSURE_PLATE")
         ? material.name().endsWith("_SHULKER_BOX") || material == Material.CHEST || material == Material.TRAPPED_CHEST || material == Material.BARREL
         : true;
   }

   private static boolean isStorage(Material material) {
      return material.name().endsWith("_SHULKER_BOX") || material == Material.CHEST || material == Material.TRAPPED_CHEST || material == Material.BARREL;
   }

   private record BlockKey(UUID worldId, int x, int y, int z) {
      private static ConnectedComponentAnalyzer.BlockKey of(Block block) {
         return new ConnectedComponentAnalyzer.BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
      }
   }
}
