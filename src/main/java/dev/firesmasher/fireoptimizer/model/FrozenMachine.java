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

package dev.firesmasher.fireoptimizer.model;

import java.util.List;
import java.util.UUID;

public record FrozenMachine(
   String id,
   String world,
   UUID worldId,
   int x,
   int y,
   int z,
   String reason,
   int activityLevel,
   long frozenAt,
   long unfrozenAt,
   String severity,
   String status,
   List<FrozenMachine.BlockCoordinate> components
) {
   public FrozenMachine {
      components = List.copyOf(components);
   }

   public int chunkX() {
      return this.x >> 4;
   }

   public int chunkZ() {
      return this.z >> 4;
   }

   public record BlockCoordinate(int x, int y, int z) {
   }
}
