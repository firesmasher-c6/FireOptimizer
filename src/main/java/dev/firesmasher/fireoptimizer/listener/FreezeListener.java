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

package dev.firesmasher.fireoptimizer.listener;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.inventory.Inventory;

public final class FreezeListener implements Listener {
   private final FireOptimizer plugin;

   public FreezeListener(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
   public void onRedstone(BlockRedstoneEvent event) {
      if (this.plugin.getFreezeManager().isFrozen(event.getBlock())) {
         event.setNewCurrent(0);
      }
   }

   @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
   public void onPistonExtend(BlockPistonExtendEvent event) {
      if (this.plugin.getFreezeManager().shouldCancelPiston(event.getBlock(), event.getBlocks())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
   public void onPistonRetract(BlockPistonRetractEvent event) {
      if (this.plugin.getFreezeManager().shouldCancelPiston(event.getBlock(), event.getBlocks())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
   public void onDispense(BlockDispenseEvent event) {
      if (this.plugin.getFreezeManager().isFrozen(event.getBlock())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
   public void onPhysics(BlockPhysicsEvent event) {
      if (this.plugin.getFreezeManager().isFrozen(event.getBlock())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
   public void onHopperTransfer(InventoryMoveItemEvent event) {
      if (!this.plugin.getFreezeManager().hasFrozen()) {
         return;
      }

      Inventory initiator = event.getInitiator();
      Inventory source = event.getSource();
      if (this.isFrozen(initiator) || this.isFrozen(source)) {
         event.setCancelled(true);
      }
   }

   private boolean isFrozen(Inventory inventory) {
      return inventory.getLocation() != null && this.plugin.getFreezeManager().isFrozen(inventory.getLocation());
   }
}
