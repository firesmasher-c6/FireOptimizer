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

package dev.firesmasher.fireoptimizer.manager;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.OptimizationResult;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.util.ArrayList;

public final class OptimizationManager {
   private final FireOptimizer plugin;

   public OptimizationManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public OptimizationResult optimizeNow() {
      PerformanceData data = this.plugin.getPerformanceManager().latest();
      ArrayList<String> actions = new ArrayList<>();
      int worlds = this.plugin.getWorldOptimizer().worldStats().size();
      actions.add("World/chunk status reviewed for " + worlds + " worlds; no chunks were forcibly loaded or unloaded.");
      if (data != null) {
         actions.add("Adaptive profile evaluated: " + this.plugin.getAutoOptimizationManager().evaluate(data));
      } else {
         actions.add("Waiting for the first performance sample.");
      }

      boolean cleanupStarted = this.plugin.getItemOptimizer().requestCleanup(true);
      actions.add(cleanupStarted ? "Bounded safe item cleanup queued." : "No item cleanup started.");
      return new OptimizationResult(this.plugin.getAutoOptimizationManager().level(), cleanupStarted, actions);
   }
}
