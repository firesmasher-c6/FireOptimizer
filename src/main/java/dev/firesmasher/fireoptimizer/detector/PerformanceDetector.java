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
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;
import org.bukkit.configuration.file.FileConfiguration;

public final class PerformanceDetector {
   private final FireOptimizer plugin;

   public PerformanceDetector(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public String severity(PerformanceData data) {
      FileConfiguration config = this.plugin.getConfiguration("performance.yml");
      return PerformanceUtils.severity(
         data.tps1m(),
         data.mspt(),
         config.getDouble("thresholds.warning-tps", 18.5),
         config.getDouble("thresholds.critical-tps", 16.0),
         config.getDouble("thresholds.warning-mspt", 50.0),
         config.getDouble("thresholds.critical-mspt", 80.0)
      );
   }
}
