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

package dev.firesmasher.fireoptimizer.analysis;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class SustainedImpactTracker {
   private final Map<String, SustainedImpactTracker.State> states = new HashMap<>();

   public synchronized int observe(String key, long sampleTime, boolean impacted) {
      SustainedImpactTracker.State state = this.states.get(key);
      if (state == null) {
         state = new SustainedImpactTracker.State(sampleTime, impacted ? 1 : 0);
         this.states.put(key, state);
         return state.consecutiveSamples;
      }

      if (sampleTime <= state.lastSampleTime) {
         return state.consecutiveSamples;
      }

      state.lastSampleTime = sampleTime;
      state.consecutiveSamples = impacted ? state.consecutiveSamples + 1 : 0;
      return state.consecutiveSamples;
   }

   public synchronized void retain(Set<String> keys) {
      this.states.keySet().retainAll(keys);
   }

   public synchronized void clear() {
      this.states.clear();
   }

   private static final class State {
      private long lastSampleTime;
      private int consecutiveSamples;

      private State(long lastSampleTime, int consecutiveSamples) {
         this.lastSampleTime = lastSampleTime;
         this.consecutiveSamples = consecutiveSamples;
      }
   }
}
