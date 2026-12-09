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
import dev.firesmasher.fireoptimizer.util.Sched;

public final class DetectionScheduler {
   private final FireOptimizer plugin;
   private Sched.Handle task;
   private int runs;

   public DetectionScheduler(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void start() {
      this.stop();
      if (this.plugin.getConfiguration("config.yml").getBoolean("lag-detection.enabled", true)) {
         long configured = this.plugin.getConfiguration("config.yml").getLong("lag-detection.scan-interval-ticks", 0L);
         long period = configured > 0L
            ? Math.max(1L, Math.min(200L, configured))
            : TaskTiming.periodTicks(this.plugin.getConfiguration("config.yml").getLong("lag-detection.scan-interval-seconds", 1L));
         // The freeze bookkeeping only needs to run about once a second, however often detection scans.
         int housekeepingEvery = (int)Math.max(1L, 20L / period);
         this.runs = 0;
         this.task = Sched.timer(
               this.plugin,
               () -> {
                  this.plugin.getLagDetectionManager().processConfirmedMachines();
                  if (++this.runs % housekeepingEvery != 0) {
                     return;
                  }

                  long quietPeriodSeconds = Math.max(
                     this.plugin.getSettings().getLong("lag-detection.scan-interval-seconds", 1L),
                     this.plugin.getSettings().getLong("lag-detection.window-seconds", 10L)
                  );
                  this.plugin.getFreezeManager().verifyPending(this.plugin.getLagDetectionManager().activitySnapshots(), quietPeriodSeconds * 1000L);
                  this.plugin.getFreezeManager().expire();
               },
               1L,
               period
            );
      }
   }

   public void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }
}
