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
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.util.ChunkUtils;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import org.bukkit.Location;

public final class EntityDetector {
   private final FireOptimizer plugin;
   private final Map<String, EntityDetector.ItemActivity> itemSpawns = new LinkedHashMap<>();
   private long cacheAt;
   private long cachedWindow = 10000L;
   private int cachedMax = 4096;
   private long lastPrune;

   public EntityDetector(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public synchronized void recordItemSpawn(Location location) {
      if (location != null && location.getWorld() != null) {
         long now = System.currentTimeMillis();
         String key = ChunkUtils.key(location.getWorld(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
         this.prune(now);
         if (!this.itemSpawns.containsKey(key) && this.itemSpawns.size() >= this.maxTrackedChunks()) {
            java.util.Iterator<String> eldest = this.itemSpawns.keySet().iterator();
            if (eldest.hasNext()) {
               eldest.next();
               eldest.remove();
            }
         }

         EntityDetector.ItemActivity current = this.itemSpawns.computeIfAbsent(key, ignored -> new EntityDetector.ItemActivity(now));
         if (now - current.windowStarted >= this.windowMillis()) {
            current.windowStarted = now;
            current.count = 0;
         }

         current.count++;
         current.lastSeen = now;
      }
   }

   public synchronized Map<String, Integer> hotItemChunks() {
      long now = System.currentTimeMillis();
      this.prune(now);
      int limit = Math.max(1, this.plugin.getConfiguration("lag-detection.yml").getInt("items.max-spawns-per-window", 80));
      Map<String, Integer> result = new HashMap<>();
      this.itemSpawns.forEach((key, activity) -> {
         if (now - activity.windowStarted <= this.windowMillis() && activity.count >= limit) {
            result.put(key, activity.count);
         }
      });
      return Map.copyOf(result);
   }

   public synchronized int cleanupExpired() {
      int before = this.itemSpawns.size();
      this.lastPrune = 0L;
      this.prune(System.currentTimeMillis());
      return before - this.itemSpawns.size();
   }

   public synchronized Map<String, Integer> excessiveMobWorlds(Map<String, PerformanceData.WorldPerformance> worlds, int limit) {
      return worlds.entrySet()
         .stream()
         .filter(entry -> entry.getValue().mobs() >= limit)
         .collect(Collectors.toUnmodifiableMap(Entry::getKey, entry -> entry.getValue().mobs()));
   }

   public synchronized Map<String, Integer> excessiveItemWorlds(Map<String, PerformanceData.WorldPerformance> worlds, int limit) {
      return worlds.entrySet()
         .stream()
         .filter(entry -> entry.getValue().items() >= limit)
         .collect(Collectors.toUnmodifiableMap(Entry::getKey, entry -> entry.getValue().items()));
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
   }

   private long windowMillis() {
      this.refresh();
      return this.cachedWindow;
   }

   private void prune(long now) {
      if (now - this.lastPrune < 1000L) {
         return;
      }

      this.lastPrune = now;
      long expiry = this.windowMillis() * 3L;
      this.itemSpawns.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > expiry);
   }

   private static final class ItemActivity {
      private long windowStarted;
      private long lastSeen;
      private int count;

      private ItemActivity(long now) {
         this.windowStarted = now;
         this.lastSeen = now;
      }
   }
}
