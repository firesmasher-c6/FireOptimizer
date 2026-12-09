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

package dev.firesmasher.fireoptimizer.util;

import java.util.Locale;

public final class PerformanceUtils {
   private PerformanceUtils() {
   }

   public static String format(double value) {
      return String.format(Locale.US, "%.2f", value);
   }

   public static double boundedPercent(double value) {
      return !Double.isFinite(value) ? -1.0 : Math.max(0.0, Math.min(100.0, value));
   }

   public static String severity(double tps, double mspt, double warningTps, double criticalTps, double warningMspt, double criticalMspt) {
      if (!(tps < criticalTps) && !(mspt >= criticalMspt)) {
         return !(tps < warningTps) && !(mspt >= warningMspt) ? "NORMAL" : "WARNING";
      } else {
         return "CRITICAL";
      }
   }
}
