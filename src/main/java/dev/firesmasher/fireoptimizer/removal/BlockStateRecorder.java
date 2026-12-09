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

package dev.firesmasher.fireoptimizer.removal;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.inventory.ItemStack;

public final class BlockStateRecorder {
   public BlockStateRecorder.RecordedBlock capture(Block block) {
      Map<Integer, String> contents = new LinkedHashMap<>();
      if (block.getState() instanceof Container container) {
         ItemStack[] items = container.getInventory().getContents();

         for (int slot = 0; slot < items.length; slot++) {
            ItemStack item = items[slot];
            if (item != null && !item.getType().isAir()) {
               contents.put(slot, Base64.getEncoder().encodeToString(item.serializeAsBytes()));
            }
         }
      }

      return new BlockStateRecorder.RecordedBlock(
         block.getWorld().getUID().toString(),
         block.getX(),
         block.getY(),
         block.getZ(),
         block.getType().name(),
         block.getBlockData().getAsString(),
         Map.copyOf(contents)
      );
   }

   public boolean restore(BlockStateRecorder.RecordedBlock snapshot) {
      return false;
   }

   public record RecordedBlock(String worldId, int x, int y, int z, String material, String blockData, Map<Integer, String> inventoryContents) {
      public RecordedBlock {
         inventoryContents = Map.copyOf(inventoryContents);
      }
   }
}
