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

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;

public final class MemoryPressureDetector {
   private final FireOptimizer plugin;
   private int consecutiveHighSamples;
   private double lastPercent;
   private String pressureLevel = "NORMAL";

   public MemoryPressureDetector(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public boolean record(PerformanceData data) {
      this.lastPercent = data.memoryPercent();
      double warning = this.plugin.getSettings().getDouble("memory.warning-percent", 85.0);
      double critical = this.plugin.getSettings().getDouble("memory.critical-percent", 95.0);
      this.pressureLevel = this.lastPercent >= critical ? "CRITICAL" : (this.lastPercent >= warning ? "WARNING" : "NORMAL");
      if (this.lastPercent >= warning) {
         this.consecutiveHighSamples++;
      } else {
         this.consecutiveHighSamples = 0;
      }

      return this.consecutiveHighSamples == 3;
   }

   public boolean isPressure() {
      return this.consecutiveHighSamples >= 3;
   }

   public String level() {
      return this.isPressure() ? this.pressureLevel : "NORMAL";
   }

   public double lastPercent() {
      return this.lastPercent;
   }
}
