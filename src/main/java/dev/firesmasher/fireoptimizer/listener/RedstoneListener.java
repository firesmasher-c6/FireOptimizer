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
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;

public final class RedstoneListener implements Listener {
   private final FireOptimizer plugin;

   public RedstoneListener(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void onRedstone(BlockRedstoneEvent event) {
      Block block = event.getBlock();
      this.plugin.getRedstoneManager().record(block);
      this.plugin.getLagDetectionManager().recordRedstone(block.getLocation());
      this.plugin.getChunkGovernor().markActivity(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void onPistonExtend(BlockPistonExtendEvent event) {
      this.handlePiston(event.getBlock(), event);
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void onPistonRetract(BlockPistonRetractEvent event) {
      this.handlePiston(event.getBlock(), event);
   }

   @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
   public void onDispense(BlockDispenseEvent event) {
      this.plugin.getChunkGovernor().markActivity(event.getBlock().getChunk());
      if (event.getBlock().getType() == Material.DISPENSER) {
         this.plugin.getLagDetectionManager().recordActivity("dispenser-activity", event.getBlock().getLocation());
      } else if (event.getBlock().getType() == Material.DROPPER) {
         this.plugin.getLagDetectionManager().recordActivity("dropper-activity", event.getBlock().getLocation());
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onHopperTransfer(InventoryMoveItemEvent event) {
      Location location = event.getInitiator().getLocation();
      if (location == null) {
         location = event.getSource().getLocation();
      }

      if (location == null) {
         location = event.getDestination().getLocation();
      }

      if (location != null) {
         this.plugin.getLagDetectionManager().recordHopper(location);
         this.plugin.getChunkGovernor().markActivity(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
      }
   }

   private void handlePiston(Block block, Cancellable event) {
      this.plugin.getChunkGovernor().markActivity(block.getWorld(), block.getX() >> 4, block.getZ() >> 4);
      int movedBlocks = event instanceof BlockPistonExtendEvent extend
         ? extend.getBlocks().size()
         : (event instanceof BlockPistonRetractEvent retract ? retract.getBlocks().size() : 1);
      this.plugin.getLagDetectionManager().recordPiston(block.getLocation(), movedBlocks);
   }
}
