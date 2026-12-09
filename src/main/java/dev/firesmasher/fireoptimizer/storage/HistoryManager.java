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

package dev.firesmasher.fireoptimizer.storage;

import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.util.ArrayDeque;
import java.util.List;

public final class HistoryManager {
   private final ArrayDeque<PerformanceData> samples = new ArrayDeque<>();
   private int capacity;

   public HistoryManager(int capacity) {
      this.setCapacity(capacity);
   }

   public void setCapacity(int capacity) {
      this.capacity = Math.max(2, capacity);

      while (this.samples.size() > this.capacity) {
         this.samples.removeFirst();
      }
   }

   public void add(PerformanceData sample) {
      this.samples.addLast(sample);

      while (this.samples.size() > this.capacity) {
         this.samples.removeFirst();
      }
   }

   public List<PerformanceData> snapshot() {
      return List.copyOf(this.samples);
   }

   public void clear() {
      this.samples.clear();
   }
}
