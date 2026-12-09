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
import dev.firesmasher.fireoptimizer.scheduler.DetectionScheduler;
import dev.firesmasher.fireoptimizer.scheduler.MonitoringScheduler;
import dev.firesmasher.fireoptimizer.scheduler.OptimizationScheduler;

public final class TaskManager {
   private final FireOptimizer plugin;
   private final MonitoringScheduler monitoringScheduler;
   private final OptimizationScheduler optimizationScheduler;
   private final DetectionScheduler detectionScheduler;

   public TaskManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.monitoringScheduler = new MonitoringScheduler(plugin);
      this.optimizationScheduler = new OptimizationScheduler(plugin);
      this.detectionScheduler = new DetectionScheduler(plugin);
   }

   public void start() {
      this.monitoringScheduler.start();
      this.optimizationScheduler.start();
      this.detectionScheduler.start();
   }

   public void stop() {
      this.monitoringScheduler.stop();
      this.optimizationScheduler.stop();
      this.detectionScheduler.stop();
      this.plugin.getLagDetectionManager().stop();
      this.plugin.getChunkOptimizer().shutdown();
      this.plugin.getItemOptimizer().shutdown();
   }
}
