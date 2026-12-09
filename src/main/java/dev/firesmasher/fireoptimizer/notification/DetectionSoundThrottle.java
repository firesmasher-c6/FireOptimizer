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

package dev.firesmasher.fireoptimizer.notification;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class DetectionSoundThrottle {
   private final Map<String, Long> lastPlayed = new ConcurrentHashMap<>();

   public boolean shouldPlay(UUID playerId, String machineId, long now, long cooldownMillis) {
      String key = playerId + ":" + machineId;
      long cooldown = Math.max(1L, cooldownMillis);
      boolean[] allowed = new boolean[]{false};
      this.lastPlayed.compute(key, (ignored, previous) -> {
         if (previous != null && now - previous < cooldown) {
            return (Long)previous;
         }

         allowed[0] = true;
         return now;
      });
      if (this.lastPlayed.size() > 4096) {
         this.lastPlayed.entrySet().removeIf(entry -> now - entry.getValue() > Math.max(60000L, cooldown * 2L));
      }

      return allowed[0];
   }
}
