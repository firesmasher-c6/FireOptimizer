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

package dev.firesmasher.fireoptimizer.optimizer;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;

public final class RedstoneOptimizer {
   private final FireOptimizer plugin;

   public RedstoneOptimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public boolean shouldCancelPhysics(Block block) {
      boolean signalBlocked = this.plugin.getRedstoneManager().isRestricted(block.getLocation()) && this.isSignalComponent(block.getType());
      boolean lagMitigation = this.plugin.getChunkOptimizer().isMitigated(block.getLocation())
         && !this.plugin.getRedstoneManager().isBypassed(block.getLocation());
      boolean configuredHotspotProtection = this.plugin
            .getSettings()
            .getBoolean("protection.cancel-related-physics", this.plugin.getSettings().getBoolean("redstone.protection.cancel-related-physics", false))
         && this.plugin.getRedstoneManager().isHot(block.getLocation())
         && !this.plugin.getRedstoneManager().isBypassed(block.getLocation());
      return (signalBlocked || lagMitigation || configuredHotspotProtection) && this.isComponent(block.getType());
   }

   public boolean isHot(Location location) {
      return this.plugin.getRedstoneManager().isHot(location);
   }

   private boolean isComponent(Material type) {
      return switch (type) {
         case REDSTONE_WIRE, REPEATER, COMPARATOR, OBSERVER, PISTON, STICKY_PISTON, DISPENSER, DROPPER, REDSTONE_TORCH, REDSTONE_WALL_TORCH -> true;
         default -> false;
      };
   }

   private boolean isSignalComponent(Material type) {
      return switch (type) {
         case REDSTONE_WIRE, REPEATER, COMPARATOR, OBSERVER, REDSTONE_TORCH, REDSTONE_WALL_TORCH -> true;
         default -> false;
      };
   }
}
