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

public final class HopperOptimizer {
   private final FireOptimizer plugin;

   public HopperOptimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public boolean allowTransfer(Location location) {
      this.plugin.getLagDetectionManager().recordHopper(location);
      boolean poweredHopperRestricted = this.plugin.getSettings().getBoolean("redstone.disable-powered-hopper-transfers", false)
         && this.plugin.getRedstoneManager().isRedstoneDisabled(location)
         && location.getBlock().getType() == Material.HOPPER
         && (location.getBlock().isBlockPowered() || location.getBlock().isBlockIndirectlyPowered());
      return !poweredHopperRestricted
         && (!this.plugin.getChunkOptimizer().isMitigated(location) || this.plugin.getRedstoneManager().isBypassed(location))
         && (
            !this.plugin.getConfiguration("redstone.yml").getBoolean("hopper-protection.enabled", false)
               || this.plugin.getRedstoneManager().isBypassed(location)
               || !this.plugin.getLagDetectionManager().isHopperHot(location)
         );
   }
}
