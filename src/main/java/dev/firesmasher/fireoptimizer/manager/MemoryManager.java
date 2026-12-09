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
import dev.firesmasher.fireoptimizer.detector.MemoryPressureDetector;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.monitor.RAMMonitor;
import dev.firesmasher.fireoptimizer.util.MemoryUtils;
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;

public final class MemoryManager {
   private final FireOptimizer plugin;
   private final RAMMonitor monitor = new RAMMonitor();
   private final MemoryPressureDetector detector;

   public MemoryManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.detector = new MemoryPressureDetector(plugin);
   }

   public RAMMonitor.MemorySample current() {
      return this.monitor.sample();
   }

   public void evaluate(PerformanceData data) {
      if (this.detector.record(data)) {
         this.plugin.getMemoryOptimizer().onMemoryPressure(data);
      }
   }

   public boolean underPressure() {
      return this.detector.isPressure();
   }

   public String pressureLevel() {
      return this.detector.level();
   }

   public double pressurePercent() {
      return this.detector.lastPercent();
   }

   public String summary() {
      RAMMonitor.MemorySample sample = this.current();
      return MemoryUtils.formatBytes(sample.used()) + " / " + MemoryUtils.formatBytes(sample.max()) + " (" + PerformanceUtils.format(sample.percent()) + "%)";
   }
}
