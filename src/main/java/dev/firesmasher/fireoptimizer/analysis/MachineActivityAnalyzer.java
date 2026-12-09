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

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

public final class MachineActivityAnalyzer {
   private final Map<String, MachineActivityAnalyzer.ActivityWindow> windows = new LinkedHashMap<>(16, 0.75F, true);
   private final int maximumTracked;
   private final long windowMillis;

   public MachineActivityAnalyzer(int maximumTracked, long windowMillis) {
      this.maximumTracked = Math.max(128, maximumTracked);
      this.windowMillis = Math.max(1000L, windowMillis);
   }

   public synchronized MachineActivityAnalyzer.Activity observe(String key, long now, int amount) {
      MachineActivityAnalyzer.ActivityWindow current = this.windows.get(key);
      if (current == null || now - current.startedAt >= this.windowMillis) {
         int previousCount = current == null ? 0 : current.count;
         int completedWindows = current == null ? 0 : current.completedWindows + 1;
         if (current == null && this.windows.size() >= this.maximumTracked) {
            Iterator<String> iterator = this.windows.keySet().iterator();
            if (iterator.hasNext()) {
               iterator.next();
               iterator.remove();
            }
         }

         current = new MachineActivityAnalyzer.ActivityWindow(now, previousCount, completedWindows);
         this.windows.put(key, current);
      }

      current.count = (int)Math.min(2147483647L, (long)current.count + Math.max(1, amount));
      current.lastSeen = now;
      return new MachineActivityAnalyzer.Activity(current.count, current.previousCount, current.completedWindows, current.count * 1000.0 / this.windowMillis);
   }

   public synchronized void prune(long now) {
      this.windows.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > this.windowMillis * 3L);
   }

   public record Activity(int eventsInWindow, int previousWindowEvents, int completedWindows, double eventsPerSecond) {
   }

   private static final class ActivityWindow {
      private final long startedAt;
      private long lastSeen;
      private int count;
      private final int previousCount;
      private final int completedWindows;

      private ActivityWindow(long startedAt, int previousCount, int completedWindows) {
         this.startedAt = startedAt;
         this.lastSeen = startedAt;
         this.previousCount = previousCount;
         this.completedWindows = completedWindows;
      }
   }
}
