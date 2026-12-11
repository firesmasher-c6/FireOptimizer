/*
 * ============================================================================
 *  GNU General Public License v3 (GPLv3)
 * ============================================================================
 *
 *  FireOptimizer  - FireSmasher (firesmasher-c6)
 *  KZOPTIMIZER    - Kaizen (arthurcpvp-tech)
 *  Full version  : 1.1.1+1.1.3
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
 * ============================================================================
 */

package dev.firesmasher.fireoptimizer.detector;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.util.ChunkUtils;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.bukkit.Location;

public final class ChunkLagDetector {
   private final FireOptimizer plugin;
   private final Map<String, ChunkLagDetector.ChunkActivity> activity = new HashMap<>();

   public ChunkLagDetector(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public synchronized void record(Location location, boolean loaded) {
      if (location != null && location.getWorld() != null) {
         String key = ChunkUtils.key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
         long now = System.currentTimeMillis();
         this.prune(now);
         if (!this.activity.containsKey(key) && this.activity.size() >= this.maxTrackedChunks()) {
            String oldest = this.activity.entrySet().stream().min(Comparator.comparingLong(entry -> entry.getValue().started)).map(Entry::getKey).orElse(null);
            if (oldest != null) {
               this.activity.remove(oldest);
            }
         }

         ChunkLagDetector.ChunkActivity counts = this.activity.computeIfAbsent(key, ignored -> new ChunkLagDetector.ChunkActivity(now));
         if (now - counts.started >= this.windowMillis()) {
            counts.reset(now);
         }

         if (loaded) {
            counts.loads++;
         } else {
            counts.unloads++;
         }
      }
   }

   public synchronized Map<String, ChunkLagDetector.ChunkActivity> excessiveLoadChunks() {
      int limit = Math.max(1, this.plugin.getConfiguration("lag-detection.yml").getInt("chunks.max-loads-per-window", 40));
      Map<String, ChunkLagDetector.ChunkActivity> result = new HashMap<>();
      this.activity.forEach((key, value) -> {
         if (System.currentTimeMillis() - value.started <= this.windowMillis() && value.loads >= limit) {
            result.put(key, value.copy());
         }
      });
      return Map.copyOf(result);
   }

   public synchronized int cleanupExpired() {
      int before = this.activity.size();
      this.prune(System.currentTimeMillis());
      return before - this.activity.size();
   }

   private long windowMillis() {
      return Math.max(1, this.plugin.getConfiguration("lag-detection.yml").getInt("window-seconds", 10)) * 1000L;
   }

   private int maxTrackedChunks() {
      return Math.max(128, this.plugin.getConfiguration("lag-detection.yml").getInt("max-tracked-chunks", 4096));
   }

   private void prune(long now) {
      long expiry = this.windowMillis() * 3L;
      this.activity.entrySet().removeIf(entry -> now - entry.getValue().started > expiry);
   }

   public static final class ChunkActivity {
      private long started;
      private int loads;
      private int unloads;

      private ChunkActivity(long started) {
         this.started = started;
      }

      private void reset(long now) {
         this.started = now;
         this.loads = 0;
         this.unloads = 0;
      }

      private ChunkLagDetector.ChunkActivity copy() {
         ChunkLagDetector.ChunkActivity copy = new ChunkLagDetector.ChunkActivity(this.started);
         copy.loads = this.loads;
         copy.unloads = this.unloads;
         return copy;
      }

      public int loads() {
         return this.loads;
      }

      public int unloads() {
         return this.unloads;
      }
   }
}
