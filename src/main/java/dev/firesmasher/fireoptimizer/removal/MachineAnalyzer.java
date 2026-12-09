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

import dev.firesmasher.fireoptimizer.analysis.MachineSeverityAnalyzer;
import dev.firesmasher.fireoptimizer.detector.MachineComponentDetector;
import org.bukkit.Location;

public final class MachineAnalyzer {
   private final MachineComponentDetector componentDetector;
   private final MachineSeverityAnalyzer severityAnalyzer = new MachineSeverityAnalyzer();

   public MachineAnalyzer(MachineComponentDetector componentDetector) {
      this.componentDetector = componentDetector;
   }

   public MachineAnalyzer.Analysis analyze(Location location, String activityType, int events, int threshold, int confirmations, double eventsPerSecond) {
      MachineComponentDetector.MachineAnalysis machine = this.componentDetector.analyze(location, activityType);
      return new MachineAnalyzer.Analysis(
         machine, this.severityAnalyzer.severity(events, threshold, confirmations), events, threshold, confirmations, eventsPerSecond
      );
   }

   public record Analysis(
      MachineComponentDetector.MachineAnalysis machine, String severity, int events, int threshold, int confirmations, double eventsPerSecond
   ) {
      public MachineAnalyzer.Analysis withSeverity(String value) {
         return new MachineAnalyzer.Analysis(this.machine, value, this.events, this.threshold, this.confirmations, this.eventsPerSecond);
      }

      public boolean confirmed(int minimumComponents, double minimumMultiplier) {
         return this.machine.confirmed()
            && this.machine.components().size() >= minimumComponents
            && this.events >= Math.ceil(Math.max(1, this.threshold) * Math.max(1.0, minimumMultiplier));
      }
   }
}
