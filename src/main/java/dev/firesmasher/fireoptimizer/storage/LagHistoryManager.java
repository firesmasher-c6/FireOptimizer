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

import dev.firesmasher.fireoptimizer.model.LagReport;
import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LagHistoryManager {
   private final ArrayDeque<LagReport.Source> history = new ArrayDeque<>();
   private final Map<String, Long> lastSeen = new LinkedHashMap<>();
   private int capacity;
   private long duplicateWindowMillis;

   public LagHistoryManager(int capacity, long duplicateWindowMillis) {
      this.setCapacity(capacity);
      this.duplicateWindowMillis = Math.max(1000L, duplicateWindowMillis);
   }

   public synchronized boolean record(LagReport.Source source) {
      long now = source.detectedAt();
      String key = key(source);
      Long previous = this.lastSeen.get(key);
      this.lastSeen.entrySet().removeIf(entry -> now - entry.getValue() > this.duplicateWindowMillis * 3L);

      while (this.lastSeen.size() > 16384) {
         this.lastSeen.remove(this.lastSeen.keySet().iterator().next());
      }

      if (previous != null && now - previous < this.duplicateWindowMillis) {
         return false;
      }

      this.lastSeen.put(key, now);
      this.history.addLast(source);

      while (this.history.size() > this.capacity) {
         this.history.removeFirst();
      }

      return true;
   }

   public synchronized List<LagReport.Source> snapshot() {
      return List.copyOf(this.history);
   }

   public synchronized int size() {
      return this.history.size();
   }

   public synchronized void configure(int newCapacity, long dedupeMillis) {
      this.setCapacity(newCapacity);
      this.duplicateWindowMillis = Math.max(1000L, dedupeMillis);
   }

   private void setCapacity(int value) {
      this.capacity = Math.max(16, Math.min(10000, value));

      while (this.history.size() > this.capacity) {
         this.history.removeFirst();
      }
   }

   private static String key(LagReport.Source source) {
      return source.world() + ":" + source.chunkX() + ":" + source.chunkZ() + ":" + source.detectionType();
   }
}
