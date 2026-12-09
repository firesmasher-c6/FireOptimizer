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

package dev.firesmasher.fireoptimizer.profiler;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.LagReport;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayDeque;
import java.util.List;
import org.bukkit.Bukkit;

public final class PerformanceProfiler {
   private final FireOptimizer plugin;
   private final ArrayDeque<PerformanceProfiler.Snapshot> history = new ArrayDeque<>();

   public PerformanceProfiler(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public PerformanceProfiler.Snapshot capture(PerformanceData data) {
      int entities = data.worlds().values().stream().mapToInt(PerformanceData.WorldPerformance::entities).sum();
      int chunks = data.worlds().values().stream().mapToInt(PerformanceData.WorldPerformance::loadedChunks).sum();
      long redstone = this.plugin.getStatisticsManager().redstoneUpdates();
      int detections = this.plugin.getLagDetectionManager().recentDetectionCount();
      LagReport report = this.plugin.getLagDetectionManager().report(data);
      long gcCount = 0L;
      long gcMillis = 0L;
      long pendingPluginTasks = 0L;
      if (!dev.firesmasher.fireoptimizer.util.Sched.FOLIA) {
         pendingPluginTasks = Bukkit.getScheduler().getPendingTasks().stream().filter(task -> task.getOwner() == this.plugin).count();
      }

      for (GarbageCollectorMXBean collector : ManagementFactory.getGarbageCollectorMXBeans()) {
         if (collector.getCollectionCount() > 0L) {
            gcCount += collector.getCollectionCount();
         }

         if (collector.getCollectionTime() > 0L) {
            gcMillis += collector.getCollectionTime();
         }
      }

      PerformanceProfiler.Snapshot snapshot = new PerformanceProfiler.Snapshot(
         data.timestamp(),
         data.tps1m(),
         data.tps5m(),
         data.mspt(),
         data.usedMemory(),
         data.maxMemory(),
         data.memoryPercent(),
         data.cpuPercent(),
         entities,
         chunks,
         redstone,
         detections,
         report.sources().size(),
         gcCount,
         gcMillis,
         pendingPluginTasks,
         this.plugin.getAutoOptimizationManager().level().name(),
         this.plugin.getAutoOptimizationManager().profile().name()
      );
      synchronized (this.history) {
         this.history.addLast(snapshot);

         while (this.history.size() > this.capacity()) {
            this.history.removeFirst();
         }

         return snapshot;
      }
   }

   public PerformanceProfiler.Snapshot latest() {
      synchronized (this.history) {
         return this.history.peekLast();
      }
   }

   public List<PerformanceProfiler.Snapshot> history() {
      synchronized (this.history) {
         return List.copyOf(this.history);
      }
   }

   public PerformanceProfiler.Comparison compare(int samples) {
      List<PerformanceProfiler.Snapshot> data = this.history();
      if (data.size() < 2) {
         return new PerformanceProfiler.Comparison(data.size(), 0.0, 0.0, 0.0, 0.0);
      }

      int count = Math.max(1, Math.min(samples, data.size() - 1));
      PerformanceProfiler.Snapshot before = data.get(data.size() - count - 1);
      PerformanceProfiler.Snapshot after = data.getLast();
      return new PerformanceProfiler.Comparison(
         count,
         after.tps1m() - before.tps1m(),
         after.mspt() - before.mspt(),
         after.memoryPercent() - before.memoryPercent(),
         !(after.cpuPercent() < 0.0) && !(before.cpuPercent() < 0.0) ? after.cpuPercent() - before.cpuPercent() : Double.NaN
      );
   }

   private int capacity() {
      return Math.max(2, Math.min(10000, this.plugin.getSettings().getInt("profiler.history-samples", 360)));
   }

   public record Comparison(int sampleCount, double tpsDelta, double msptDelta, double memoryPercentDelta, double cpuPercentDelta) {
   }

   public record Snapshot(
      long timestamp,
      double tps1m,
      double tps5m,
      double mspt,
      long usedMemory,
      long maxMemory,
      double memoryPercent,
      double cpuPercent,
      int entities,
      int loadedChunks,
      long redstoneUpdates,
      int lagDetections,
      int activeLagSources,
      long gcCount,
      long gcMillis,
      long pendingPluginTasks,
      String optimizationLevel,
      String profile
   ) {
   }
}
