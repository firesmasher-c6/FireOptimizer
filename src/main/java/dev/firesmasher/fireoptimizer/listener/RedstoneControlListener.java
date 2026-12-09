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
import dev.firesmasher.fireoptimizer.manager.RedstoneManager;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockRedstoneEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;

/**
 * Enforces the redstone switches (global, per world, and "pause on critical TPS").
 * <p>
 * Signal changes are held at their old value, and pistons / dispensers / droppers do nothing, so a switched-off area keeps its
 * current state instead of being broken or reset. Players holding {@code fireoptimizer.bypass} nearby are exempt.
 */
public final class RedstoneControlListener implements Listener {
   private final FireOptimizer plugin;

   public RedstoneControlListener(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private RedstoneManager redstone() {
      return this.plugin.getRedstoneManager();
   }

   // Runs before RedstoneListener / FreezeListener (HIGHEST) so a held-back signal is what they see.
   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onRedstone(BlockRedstoneEvent event) {
      if (this.redstone().shouldBlock(event.getBlock().getLocation())) {
         event.setNewCurrent(event.getOldCurrent());
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onPistonExtend(BlockPistonExtendEvent event) {
      if (this.redstone().shouldBlock(event.getBlock().getLocation())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onPistonRetract(BlockPistonRetractEvent event) {
      if (this.redstone().shouldBlock(event.getBlock().getLocation())) {
         event.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onDispense(BlockDispenseEvent event) {
      if (this.redstone().shouldBlock(event.getBlock().getLocation())) {
         event.setCancelled(true);
      }
   }

   /**
    * Hopper protection: holds back transfers from a hopper chunk that is temporarily throttled after a lag detection, or
    * (when redstone.hopper-protection.enabled) from a hopper the detector currently rates as hot.
    */
   @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
   public void onHopper(InventoryMoveItemEvent event) {
      Location location = event.getInitiator().getLocation();
      if (location == null) {
         location = event.getSource().getLocation();
      }

      if (location == null || location.getWorld() == null) {
         return;
      }

      boolean hot = this.plugin.getSettings().getBoolean("redstone.hopper-protection.enabled", false) && this.plugin.getLagDetectionManager().isHopperHot(location);
      if ((hot || this.plugin.getChunkOptimizer().isMitigated(location)) && !this.redstone().isBypassed(location)) {
         event.setCancelled(true);
      }
   }
}
