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

import dev.firesmasher.fireoptimizer.detector.MachineComponentDetector;
import java.util.List;

public final class ComponentRemovalEngine {
   public ComponentRemovalEngine.Result remove(MachineComponentDetector.MachineAnalysis machine, String mode, int maxBlocks) {
      return !machine.confirmed()
         ? new ComponentRemovalEngine.Result(List.of(), 0, "Machine component analysis was inconclusive")
         : new ComponentRemovalEngine.Result(List.of(), 0, "Block removal is disabled; use freeze management to stop the machine without changing blocks.");
   }

   public record Result(List<BlockStateRecorder.RecordedBlock> modifiedBlocks, int modifiedCount, String detail) {
      public Result {
         modifiedBlocks = List.copyOf(modifiedBlocks);
      }
   }
}
