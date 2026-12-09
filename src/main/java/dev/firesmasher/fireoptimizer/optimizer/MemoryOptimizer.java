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

package dev.firesmasher.fireoptimizer.optimizer;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.util.MemoryUtils;

public final class MemoryOptimizer {
   private final FireOptimizer plugin;

   public MemoryOptimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void onMemoryPressure(PerformanceData data) {
      if (this.plugin.getSettings().getBoolean("memory.cache-cleanup.enabled", true)) {
         int removed = this.plugin.getLagDetectionManager().compactCaches();
         if (removed > 0) {
            this.plugin
               .getLogger()
               .info("Memory-pressure cache cleanup removed " + removed + " expired activity entries; JVM memory leaks are not automatically repaired.");
         }
      }
   }

   public String diagnostics(PerformanceData data) {
      return "Heap " + MemoryUtils.formatBytes(data.usedMemory()) + " / " + MemoryUtils.formatBytes(data.maxMemory()) + ", " + data.memoryPercent() + "%";
   }
}
