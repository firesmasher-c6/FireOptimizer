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

public final class PistonMachineDetector {
   public boolean detects(List<Block> components, String activityType) {
      long pistons = RedstoneClockDetector.count(components, Material.PISTON) + RedstoneClockDetector.count(components, Material.STICKY_PISTON);
      boolean repeatedDrive = pistons >= 2L;
      boolean singlePistonClock = pistons == 1L
         && RedstoneClockDetector.hasPhysicalLoop(components)
         && (RedstoneClockDetector.count(components, Material.OBSERVER) >= 2L || RedstoneClockDetector.count(components, Material.REPEATER) >= 2L);
      return (repeatedDrive || singlePistonClock) && "piston-activity".equals(activityType);
   }
}
