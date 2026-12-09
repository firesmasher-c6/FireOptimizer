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

package dev.firesmasher.fireoptimizer.scheduler;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.util.Sched;

public final class OptimizationScheduler {
   private final FireOptimizer plugin;
   private Sched.Handle task;

   public OptimizationScheduler(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void start() {
      this.stop();
      long period = TaskTiming.periodTicks(this.plugin.getConfiguration("config.yml").getLong("auto-optimization.interval-seconds", 20L));
      this.task = Sched.timer(this.plugin, () -> {
         PerformanceData data = this.plugin.getPerformanceManager().latest();
         if (data != null) {
            this.plugin.getAutoOptimizationManager().evaluate(data);
            this.plugin.getChunkGovernor().mitigateOverloadedWorlds();
         }
      }, 1L, period);
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }
}
