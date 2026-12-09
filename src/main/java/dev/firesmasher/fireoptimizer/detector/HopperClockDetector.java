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

import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.Block;

public final class HopperClockDetector {
   public boolean detects(List<Block> components) {
      long hoppers = RedstoneClockDetector.count(components, Material.HOPPER);
      long timingComponents = RedstoneClockDetector.count(components, Material.COMPARATOR)
         + RedstoneClockDetector.count(components, Material.REDSTONE_TORCH)
         + RedstoneClockDetector.count(components, Material.REDSTONE_WALL_TORCH);
      return hoppers >= 4L && timingComponents > 0L && RedstoneClockDetector.hasPhysicalLoop(components);
   }
}
