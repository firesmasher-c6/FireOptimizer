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
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

public final class BlockRestoreManager {
   private final FireOptimizer plugin;
   private final BlockStateRecorder recorder;
   private final RemovalProtectionManager protection;

   public BlockRestoreManager(FireOptimizer plugin, BlockStateRecorder recorder, RemovalProtectionManager protection) {
      this.plugin = plugin;
      this.recorder = recorder;
      this.protection = protection;
   }

   public boolean restore(BlockStateRecorder.RecordedBlock snapshot) {
      World world = Bukkit.getWorld(UUID.fromString(snapshot.worldId()));
      if (world != null && world.isChunkLoaded(snapshot.x() >> 4, snapshot.z() >> 4)) {
         Block block = world.getBlockAt(snapshot.x(), snapshot.y(), snapshot.z());
         if (block.getType().isAir() && this.protection.canModify(block)) {
            boolean restored = this.recorder.restore(snapshot);
            if (restored) {
               this.plugin.getLogger().info("Rollback restored " + world.getName() + " " + snapshot.x() + "," + snapshot.y() + "," + snapshot.z() + ".");
            }

            return restored;
         } else {
            return false;
         }
      } else {
         return false;
      }
   }
}
