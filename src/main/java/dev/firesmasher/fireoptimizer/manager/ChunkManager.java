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
import dev.firesmasher.fireoptimizer.detector.ChunkLagDetector;
import dev.firesmasher.fireoptimizer.monitor.ChunkMonitor;
import java.util.Map;
import org.bukkit.Location;

public final class ChunkManager {
   private final FireOptimizer plugin;
   private final ChunkMonitor monitor = new ChunkMonitor();
   private final ChunkLagDetector detector;

   public ChunkManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.detector = new ChunkLagDetector(plugin);
   }

   public void record(Location location, boolean loaded) {
      this.detector.record(location, loaded);
      this.plugin.getStatisticsManager().recordChunk(loaded);
   }

   public Map<String, Integer> loadedByWorld() {
      return this.monitor.loadedChunksByWorld();
   }

   public Map<String, ChunkLagDetector.ChunkActivity> excessiveLoadChunks() {
      return this.detector.excessiveLoadChunks();
   }

   public ChunkLagDetector detector() {
      return this.detector;
   }

   public int cleanupExpired() {
      return this.detector.cleanupExpired();
   }
}
