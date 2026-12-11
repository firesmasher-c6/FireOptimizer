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
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.bukkit.Location;
import org.bukkit.block.Block;

public final class RedstoneDetector {
   private final FireOptimizer plugin;
   private final Map<String, RedstoneDetector.Counter> updates = new LinkedHashMap<>();
   private long cacheAt;
   private long cachedWindow = 10000L;
   private int cachedMax = 4096;
   private int cachedLimit = 500;
   private long lastPrune;

   public RedstoneDetector(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public synchronized void record(Block block) {
      Location location = block.getLocation();
      String key = ChunkUtils.key(block.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
      this.prune();
      if (!this.updates.containsKey(key) && this.updates.size() >= this.maxTrackedChunks()) {
         java.util.Iterator<String> eldest = this.updates.keySet().iterator();
         if (eldest.hasNext()) {
            eldest.next();
            eldest.remove();
         }
      }

      RedstoneDetector.Counter counter = this.activeCounter(key);
      counter.count++;
   }

   public synchronized boolean isHot(Location location) {
      if (location != null && location.getWorld() != null) {
         String key = ChunkUtils.key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
         RedstoneDetector.Counter counter = this.updates.get(key);
         if (counter != null && System.currentTimeMillis() - counter.started < this.windowMillis()) {
            int limit = this.cachedLimit;
            return counter.count >= this.plugin.getAutoOptimizationManager().scaledLimit(limit);
         } else {
            return false;
         }
      } else {
         return false;
      }
   }

   public synchronized Map<String, Integer> hotChunks() {
      Map<String, Integer> result = new HashMap<>();
      this.refresh();
      int limit = this.cachedLimit;

      for (Entry<String, RedstoneDetector.Counter> entry : this.updates.entrySet()) {
         if (System.currentTimeMillis() - entry.getValue().started <= this.windowMillis()
            && entry.getValue().count >= this.plugin.getAutoOptimizationManager().scaledLimit(limit)) {
            result.put(entry.getKey(), entry.getValue().count);
         }
      }

      return Map.copyOf(result);
   }

   public synchronized int cleanupExpired() {
      int before = this.updates.size();
      this.lastPrune = 0L;
      this.prune();
      return before - this.updates.size();
   }

   private RedstoneDetector.Counter activeCounter(String key) {
      long now = System.currentTimeMillis();
      RedstoneDetector.Counter counter = this.updates.get(key);
      if (counter == null || now - counter.started >= this.windowMillis()) {
         counter = new RedstoneDetector.Counter(now);
         this.updates.put(key, counter);
      }

      return counter;
   }

   private long windowMillis() {
      this.refresh();
      return this.cachedWindow;
   }

   private int maxTrackedChunks() {
      this.refresh();
      return this.cachedMax;
   }

   private void refresh() {
      long now = System.currentTimeMillis();
      if (now - this.cacheAt < 1000L) {
         return;
      }

      this.cacheAt = now;
      org.bukkit.configuration.file.FileConfiguration cfg = this.plugin.getConfiguration("lag-detection.yml");
      this.cachedWindow = Math.max(1, cfg.getInt("window-seconds", 10)) * 1000L;
      this.cachedMax = Math.max(128, cfg.getInt("max-tracked-chunks", 4096));
      this.cachedLimit = Math.max(1, cfg.getInt("redstone.max-updates-per-window", 500));
   }

   private void prune() {
      long now = System.currentTimeMillis();
      if (now - this.lastPrune < 1000L) {
         return;
      }

      this.lastPrune = now;
      long expiry = this.windowMillis() * 3L;
      this.updates.entrySet().removeIf(entry -> now - entry.getValue().started > expiry);
   }

   private static final class Counter {
      private final long started;
      private int count;

      private Counter(long started) {
         this.started = started;
      }
   }
}
