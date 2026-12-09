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

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.OptimizationProfile;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.profiler.PerformanceProfiler;
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class ServerLoadAnalyzer {
   private final FireOptimizer plugin;

   public ServerLoadAnalyzer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public ServerLoadAnalyzer.Analysis analyze(PerformanceData data) {
      String severity = PerformanceUtils.severity(
         data.tps1m(),
         data.mspt(),
         this.plugin.getSettings().getDouble("performance.thresholds.warning-tps", 18.5),
         this.plugin.getSettings().getDouble("performance.thresholds.critical-tps", 16.0),
         this.plugin.getSettings().getDouble("performance.thresholds.warning-mspt", 50.0),
         this.plugin.getSettings().getDouble("performance.thresholds.critical-mspt", 80.0)
      );
      List<ServerLoadAnalyzer.Priority> priorities = new ArrayList<>();
      if (data.tps1m() <= this.plugin.getSettings().getDouble("performance.thresholds.critical-tps", 16.0)) {
         priorities.add(new ServerLoadAnalyzer.Priority("TPS", "CRITICAL", "Reduce optional background work until TPS recovers."));
      } else if (data.tps1m() <= this.plugin.getSettings().getDouble("performance.thresholds.warning-tps", 18.5)) {
         priorities.add(new ServerLoadAnalyzer.Priority("TPS", "HIGH", "Inspect active lag sources and limit optional scans."));
      }

      if (data.mspt() >= this.plugin.getSettings().getDouble("performance.thresholds.critical-mspt", 80.0)) {
         priorities.add(new ServerLoadAnalyzer.Priority("MSPT", "CRITICAL", "Prioritize event-level protection for hot chunks."));
      } else if (data.mspt() >= this.plugin.getSettings().getDouble("performance.thresholds.warning-mspt", 50.0)) {
         priorities.add(new ServerLoadAnalyzer.Priority("MSPT", "HIGH", "Review redstone and entity activity."));
      }

      if (data.memoryPercent() >= this.plugin.getSettings().getDouble("memory.critical-percent", 95.0)) {
         priorities.add(new ServerLoadAnalyzer.Priority("MEMORY", "HIGH", "Notify administrators and avoid allocating optional caches."));
      }

      if (!this.plugin.getEntityGovernor().inspect(data).isEmpty()) {
         priorities.add(new ServerLoadAnalyzer.Priority("ENTITIES", "HIGH", "Review per-world entity activity; natural mob spawns are governed."));
      }

      if (!this.plugin.getChunkGovernor().overloadedWorlds().isEmpty()) {
         priorities.add(new ServerLoadAnalyzer.Priority("CHUNKS", "HIGH", "Review loaded chunks; only safe, non-player chunks are eligible to unload."));
      }

      PerformanceProfiler.Snapshot profiler = this.plugin.getPerformanceProfiler().latest();
      if (profiler != null && profiler.pendingPluginTasks() >= this.plugin.getSettings().getLong("profiler.plugin-task-warning", 100L)) {
         priorities.add(
            new ServerLoadAnalyzer.Priority("PLUGIN_TASKS", "MEDIUM", "Review this plugin's scheduled-task count and disable unnecessary scheduled work.")
         );
      }

      priorities.sort(Comparator.<ServerLoadAnalyzer.Priority>comparingInt(priority -> rank(priority.severity())).reversed());
      return new ServerLoadAnalyzer.Analysis(
         severity,
         List.copyOf(priorities),
         data.worlds().values().stream().mapToInt(PerformanceData.WorldPerformance::entities).sum(),
         data.worlds().values().stream().mapToInt(PerformanceData.WorldPerformance::loadedChunks).sum(),
         OptimizationProfile.parse(this.plugin.getSettings().getString("optimization-profiles.active", "BALANCED"))
      );
   }

   private static int rank(String severity) {
      return switch (severity) {
         case "CRITICAL" -> 3;
         case "HIGH" -> 2;
         case "MEDIUM" -> 1;
         default -> 0;
      };
   }

   public record Analysis(String severity, List<ServerLoadAnalyzer.Priority> priorities, int entities, int loadedChunks, OptimizationProfile profile) {
   }

   public record Priority(String category, String severity, String recommendation) {
   }
}
