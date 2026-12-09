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

package dev.firesmasher.fireoptimizer.model;

import java.util.List;

public record LagReport(long generatedAt, String severity, List<LagReport.Source> sources) {
   public LagReport {
      sources = List.copyOf(sources);
   }

   public record Source(
      String world,
      int chunkX,
      int chunkZ,
      int redstoneUpdates,
      int hopperTransfers,
      int itemSpawns,
      int chunkLoads,
      int chunkUnloads,
      int blockX,
      int blockY,
      int blockZ,
      String detectionType,
      String severity,
      int activityCount,
      long detectedAt,
      String mitigationResult,
      int activityThreshold
   ) {
      public Source(String world, int chunkX, int chunkZ, int redstoneUpdates, int hopperTransfers, int itemSpawns, int chunkLoads, int chunkUnloads) {
         this(
            world,
            chunkX,
            chunkZ,
            redstoneUpdates,
            hopperTransfers,
            itemSpawns,
            chunkLoads,
            chunkUnloads,
            chunkX * 16 + 8,
            0,
            chunkZ * 16 + 8,
            "chunk-activity",
            "LOW",
            Math.max(Math.max(redstoneUpdates, hopperTransfers), Math.max(itemSpawns, chunkLoads)),
            System.currentTimeMillis(),
            "Monitoring only",
            1
         );
      }

      public Source(
         String world,
         int chunkX,
         int chunkZ,
         int redstoneUpdates,
         int hopperTransfers,
         int itemSpawns,
         int chunkLoads,
         int chunkUnloads,
         int blockX,
         int blockY,
         int blockZ,
         String detectionType,
         String severity,
         int activityCount,
         long detectedAt,
         String mitigationResult
      ) {
         this(
            world,
            chunkX,
            chunkZ,
            redstoneUpdates,
            hopperTransfers,
            itemSpawns,
            chunkLoads,
            chunkUnloads,
            blockX,
            blockY,
            blockZ,
            detectionType,
            severity,
            activityCount,
            detectedAt,
            mitigationResult,
            Math.max(1, activityCount)
         );
      }

      public LagReport.Source withMitigation(String result) {
         return new LagReport.Source(
            this.world,
            this.chunkX,
            this.chunkZ,
            this.redstoneUpdates,
            this.hopperTransfers,
            this.itemSpawns,
            this.chunkLoads,
            this.chunkUnloads,
            this.blockX,
            this.blockY,
            this.blockZ,
            this.detectionType,
            this.severity,
            this.activityCount,
            this.detectedAt,
            result,
            this.activityThreshold
         );
      }

      public double confidence() {
         double ratio = (double)this.activityCount / Math.max(1, this.activityThreshold);
         return Math.max(0.5, Math.min(0.99, 0.5 + ratio * 0.1));
      }
   }
}
