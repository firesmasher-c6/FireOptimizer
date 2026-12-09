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

public final class MonitoringScheduler {
   private final FireOptimizer plugin;
   private Sched.Handle task;

   public MonitoringScheduler(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void start() {
      this.stop();
      long period = TaskTiming.periodTicks(this.plugin.getConfiguration("config.yml").getLong("performance.interval-seconds", 10L));
      this.task = Sched.timer(
               this.plugin,
            () -> {
               PerformanceData sample = this.plugin.getPerformanceManager().sample();
               this.plugin.getMemoryManager().evaluate(sample);
               if (sample.tps1m() <= this.plugin.getSettings().getDouble("performance.thresholds.critical-tps", 16.0)
                  || sample.mspt() >= this.plugin.getSettings().getDouble("performance.thresholds.critical-mspt", 80.0)) {
                  this.plugin.getLagDetectionManager().processConfirmedMachines();
               }
            },
            1L,
            period
         );
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }
}
