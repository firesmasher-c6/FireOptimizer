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

package dev.firesmasher.fireoptimizer.manager;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.monitor.CPUMonitor;
import dev.firesmasher.fireoptimizer.monitor.MSPTMonitor;
import dev.firesmasher.fireoptimizer.monitor.RAMMonitor;
import dev.firesmasher.fireoptimizer.monitor.TPSMonitor;
import dev.firesmasher.fireoptimizer.storage.HistoryManager;
import java.util.Map;

public final class PerformanceManager {
   private final FireOptimizer plugin;
   private final TPSMonitor tps = new TPSMonitor();
   private final MSPTMonitor mspt = new MSPTMonitor();
   private final RAMMonitor ram = new RAMMonitor();
   private final CPUMonitor cpu = new CPUMonitor();
   private final HistoryManager history;
   private PerformanceData latest;

   public PerformanceManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.history = new HistoryManager(plugin.getConfiguration("performance.yml").getInt("history-samples", 120));
   }

   public PerformanceData sample() {
      long now = System.currentTimeMillis();
      Map<String, PerformanceData.WorldPerformance> worldSnapshot = this.plugin.getEntityManager().scan();
      RAMMonitor.MemorySample memory = this.ram.sample();
      PerformanceData data = new PerformanceData(
         now,
         this.tps.oneMinute(),
         this.tps.fiveMinutes(),
         this.mspt.average(),
         memory.used(),
         memory.max(),
         memory.percent(),
         this.cpu.processPercent(),
         worldSnapshot
      );
      this.latest = data;
      this.history.setCapacity(this.plugin.getConfiguration("performance.yml").getInt("history-samples", 120));
      this.history.add(data);
      this.plugin.getStatisticsManager().recordSample();
      this.plugin.getPerformanceProfiler().capture(data);
      this.plugin.getProtectionManager().evaluate(data);
      return data;
   }

   public PerformanceData latest() {
      return this.latest;
   }

   public HistoryManager history() {
      return this.history;
   }
}
