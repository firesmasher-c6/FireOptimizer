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

package dev.firesmasher.fireoptimizer.removal;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.detector.MachineComponentDetector;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;

public final class LagMachineRemovalManager implements AutoCloseable {
   private final FireOptimizer plugin;
   private final RemovalProtectionManager protection;
   private final BlockStateRecorder recorder;
   private final RemovalHistoryManager history;
   private final BlockRestoreManager restoreManager;
   private final RemovalRollbackManager rollbackManager;

   public LagMachineRemovalManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.protection = new RemovalProtectionManager(plugin);
      this.recorder = new BlockStateRecorder();
      this.history = new RemovalHistoryManager(plugin);
      this.restoreManager = new BlockRestoreManager(plugin, this.recorder, this.protection);
      this.rollbackManager = new RemovalRollbackManager(this.history, this.restoreManager);
   }

   public LagMachineRemovalManager.RemovalResult remove(
      MachineComponentDetector.MachineAnalysis machine, Location location, String player, String severity, boolean automatic
   ) {
      return new LagMachineRemovalManager.RemovalResult(null, 0, "Lag-machine block removal is disabled; use freeze management to stop activity safely.");
   }

   public RemovalRollbackManager.RollbackResult rollback(UUID id) {
      return !this.plugin.getSettings().getBoolean("rollback.enabled", true)
         ? new RemovalRollbackManager.RollbackResult(0, 0, "Rollback is disabled")
         : this.rollbackManager.rollback(id);
   }

   public List<RemovalHistoryManager.Operation> history() {
      return this.history.history();
   }

   @Override
   public void close() {
      this.history.close();
   }

   public record RemovalResult(UUID id, int blocks, String detail) {
      public boolean changedWorld() {
         return this.blocks > 0;
      }
   }
}
