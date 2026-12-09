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
import dev.firesmasher.fireoptimizer.detector.BlockActivityDetector;
import dev.firesmasher.fireoptimizer.detector.HopperDetector;
import dev.firesmasher.fireoptimizer.detector.LagMachineDetector;
import dev.firesmasher.fireoptimizer.model.LagReport;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.storage.LagHistoryManager;
import java.util.List;
import org.bukkit.Location;

public final class LagDetectionManager {
   private final FireOptimizer plugin;
   private final HopperDetector hopperDetector;
   private final LagMachineDetector machineDetector;
   private final LagHistoryManager history;

   public LagDetectionManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.hopperDetector = new HopperDetector(plugin);
      this.machineDetector = new LagMachineDetector(plugin);
      this.history = new LagHistoryManager(
         plugin.getSettings().getInt("lag-detection.history-samples", 500),
         plugin.getSettings().getLong("lag-detection.alerts.repeat-cooldown-seconds", 30L) * 1000L
      );
   }

   public void recordHopper(Location location) {
      this.hopperDetector.record(location);
      this.machineDetector.record("hopper-clock", location);
   }

   public void recordItemSpawn(Location location) {
      this.plugin.getEntityManager().recordItemSpawn(location);
   }

   public void recordActivity(String type, Location location) {
      this.machineDetector.record(type, location);
   }

   public void recordRedstone(Location location) {
      this.machineDetector.record("redstone-clock", location);
   }

   public void recordPiston(Location location) {
      this.machineDetector.record("piston-activity", location);
   }

   public void recordPiston(Location location, int movedBlocks) {
      this.machineDetector.recordPiston(location, movedBlocks);
   }

   public void recordBlockActivity(Location location) {
      this.machineDetector.record("block-activity", location);
   }

   public void recordChunkActivity(Location location) {
      this.machineDetector.record("chunk-activity", location);
   }

   public boolean isHopperHot(Location location) {
      return this.hopperDetector.isHot(location);
   }

   public LagReport report(PerformanceData data) {
      LagReport report = this.machineDetector.report(data);
      this.history
         .configure(
            this.plugin.getSettings().getInt("lag-detection.history-samples", 500),
            this.plugin.getSettings().getLong("lag-detection.alerts.repeat-cooldown-seconds", 30L) * 1000L
         );
      report.sources().forEach(this.history::record);
      return report;
   }

   public List<LagReport.Source> history() {
      return this.history.snapshot();
   }

   public int recentDetectionCount() {
      return this.history.size();
   }

   public List<LagMachineDetector.ConfirmedMachine> recentConfirmed() {
      return this.machineDetector.recentConfirmed();
   }

   public List<BlockActivityDetector.ActivitySnapshot> activitySnapshots() {
      return this.machineDetector.activitySnapshots();
   }

   public HopperDetector hopperDetector() {
      return this.hopperDetector;
   }

   public int compactCaches() {
      return this.machineDetector.cleanupExpired()
         + this.hopperDetector.cleanupExpired()
         + this.plugin.getEntityManager().detector().cleanupExpired()
         + this.plugin.getRedstoneManager().cleanupExpired()
         + this.plugin.getChunkManager().cleanupExpired();
   }

   public void processConfirmedMachines() {
      this.machineDetector.processConfirmedMachines();
   }

   public void stop() {
      this.machineDetector.stop();
   }
}
