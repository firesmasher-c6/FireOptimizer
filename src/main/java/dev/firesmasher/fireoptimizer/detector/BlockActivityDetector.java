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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;

public final class BlockActivityDetector {
   private static final Set<String> KNOWN_TYPES = Set.of(
      "redstone-clock",
      "hopper-clock",
      "dispenser-activity",
      "dropper-activity",
      "piston-activity",
      "observer-activity",
      "block-activity",
      "entity-activity",
      "chunk-activity",
      "tnt-activity",
      "falling-block-activity",
      "fluid-activity",
      "death-activity",
      "crafter-activity"
   );
   private static final Set<String> CHUNK_KEYED = Set.of("entity-activity", "death-activity");
   private final FireOptimizer plugin;
   private final Map<BlockActivityDetector.Key, BlockActivityDetector.Counter> activity = new LinkedHashMap<>(16, 0.75F, true);
   private final Map<String, Integer> thresholdCache = new java.util.HashMap<>();
   private long lastPruneAt;
   private long cacheAt;
   private long cachedWindow = 10000L;
   private int cachedMaxEntries = 32768;
   private boolean cachedEnabled = true;
   private long lastHotAt;

   public BlockActivityDetector(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public synchronized BlockActivityDetector.ActivitySnapshot record(String type, Location location) {
      return this.record(type, location, 1);
   }

   public synchronized BlockActivityDetector.ActivitySnapshot record(String type, Location location, int amount) {
      if (location != null && location.getWorld() != null && type != null) {
         String normalizedType = type.toLowerCase(Locale.ROOT);
         long now = System.currentTimeMillis();
         this.refreshCache(now);
         String worldName = location.getWorld().getName();
         BlockActivityDetector.Key key = CHUNK_KEYED.contains(normalizedType)
            ? new BlockActivityDetector.Key(worldName, location.getBlockX() >> 4, Integer.MIN_VALUE, location.getBlockZ() >> 4, normalizedType)
            : new BlockActivityDetector.Key(worldName, location.getBlockX(), location.getBlockY(), location.getBlockZ(), normalizedType);
         long window = this.cachedWindow;
         BlockActivityDetector.Counter counter = this.activity.get(key);
         if (counter == null) {
            if (this.activity.size() >= this.cachedMaxEntries) {
               this.evictOldest();
            }

            counter = new BlockActivityDetector.Counter(
               location.getWorld().getName(), location.getBlockX(), location.getBlockY(), location.getBlockZ(), normalizedType, now
            );
            this.activity.put(key, counter);
         } else if (now - counter.windowStarted >= window) {
            counter.reset(now);
         }

         int previousCount = counter.count;
         counter.count = (int)Math.min(2147483647L, (long)counter.count + Math.max(1, amount));
         counter.lastSeen = now;
         if (now - this.lastPruneAt >= 1000L) {
            this.lastPruneAt = now;
            long expiry = window * 3L;
            this.activity.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > expiry);
         }

         int threshold = this.threshold(normalizedType);
         if (counter.count >= threshold) {
            this.lastHotAt = now;
         }

         return previousCount < threshold && counter.count >= threshold
            ? new BlockActivityDetector.ActivitySnapshot(counter.world, counter.x, counter.y, counter.z, counter.type, counter.count, threshold, now)
            : null;
      } else {
         return null;
      }
   }

   /** True while at least one counter may be at or over its threshold; false means a full scan would find nothing. */
   public synchronized boolean maybeHot(long now) {
      return now - this.lastHotAt <= this.cachedWindow + 250L;
   }

   public synchronized boolean enabled() {
      this.refreshCache(System.currentTimeMillis());
      return this.cachedEnabled;
   }

   private void refreshCache(long now) {
      if (now - this.cacheAt < 1000L) {
         return;
      }

      this.cacheAt = now;
      org.bukkit.configuration.file.FileConfiguration config = this.plugin.getConfiguration("config.yml");
      this.cachedEnabled = config.getBoolean("lag-detection.enabled", true);
      this.cachedWindow = Math.max(1, config.getInt("lag-detection.window-seconds", 10)) * 1000L;
      int chunks = Math.max(128, config.getInt("lag-detection.max-tracked-chunks", 4096));
      this.cachedMaxEntries = (int)Math.min(100000L, Math.max(2048L, chunks * 8L));
      this.thresholdCache.clear();
   }

   public synchronized List<BlockActivityDetector.ActivitySnapshot> hotActivity() {
      long now = System.currentTimeMillis();
      long window = this.cachedWindow;
      ArrayList<BlockActivityDetector.ActivitySnapshot> result = new ArrayList<>();
      this.activity
         .values()
         .forEach(
            counter -> {
               int threshold = this.threshold(counter.type);
               if (now - counter.windowStarted <= window && counter.count >= threshold) {
                  result.add(
                     new BlockActivityDetector.ActivitySnapshot(
                        counter.world, counter.x, counter.y, counter.z, counter.type, counter.count, threshold, counter.lastSeen
                     )
                  );
               }
            }
         );
      result.sort(
         Comparator.comparingInt(BlockActivityDetector::priority)
            .thenComparing(Comparator.comparingDouble(BlockActivityDetector::activityRatio).reversed())
            .thenComparing(Comparator.comparingLong(BlockActivityDetector.ActivitySnapshot::timestamp).reversed())
      );
      return List.copyOf(result);
   }

   public synchronized List<BlockActivityDetector.ActivitySnapshot> recentActivity() {
      long now = System.currentTimeMillis();
      long window = this.cachedWindow;
      ArrayList<BlockActivityDetector.ActivitySnapshot> result = new ArrayList<>();
      this.activity
         .values()
         .forEach(
            counter -> {
               if (counter.count > 0 && now - counter.lastSeen <= window) {
                  result.add(
                     new BlockActivityDetector.ActivitySnapshot(
                        counter.world, counter.x, counter.y, counter.z, counter.type, counter.count, this.threshold(counter.type), counter.lastSeen
                     )
                  );
               }
            }
         );
      result.sort(Comparator.comparingLong(BlockActivityDetector.ActivitySnapshot::timestamp).reversed());
      return List.copyOf(result);
   }

   static int priority(BlockActivityDetector.ActivitySnapshot activity) {
      return switch (activity.type()) {
         case "chunk-activity" -> 0;
         case "redstone-clock", "hopper-clock", "piston-activity", "tnt-activity", "falling-block-activity" -> 1;
         case "observer-activity", "dispenser-activity", "dropper-activity", "crafter-activity", "fluid-activity" -> 2;
         default -> 3;
      };
   }

   private static double activityRatio(BlockActivityDetector.ActivitySnapshot activity) {
      return (double)activity.count() / Math.max(1, activity.threshold());
   }

   public synchronized int cleanupExpired() {
      int before = this.activity.size();
      long expiry = this.windowMillis() * 3L;
      long now = System.currentTimeMillis();
      this.activity.entrySet().removeIf(entry -> now - entry.getValue().lastSeen > expiry);
      return before - this.activity.size();
   }

   private int threshold(String type) {
      Integer cached = this.thresholdCache.get(type);
      if (cached != null) {
         return cached;
      }

      String path = KNOWN_TYPES.contains(type) ? type : null;
      int configured = Math.max(1, path == null ? 100 : this.plugin.getConfiguration("config.yml").getInt("lag-detection.thresholds." + path, 100));
      int scaled = this.plugin.getAutoOptimizationManager().scaledLimit(configured);
      this.thresholdCache.put(type, scaled);
      return scaled;
   }

   private long windowMillis() {
      return Math.max(1, this.plugin.getConfiguration("config.yml").getInt("lag-detection.window-seconds", 10)) * 1000L;
   }

   private void evictOldest() {
      Iterator<BlockActivityDetector.Key> iterator = this.activity.keySet().iterator();
      if (iterator.hasNext()) {
         iterator.next();
         iterator.remove();
      }
   }

   private record Key(String world, int x, int y, int z, String type) {
   }

   public record ActivitySnapshot(String world, int x, int y, int z, String type, int count, int threshold, long timestamp) {
   }

   private static final class Counter {
      private final String world;
      private final int x;
      private final int y;
      private final int z;
      private final String type;
      private long windowStarted;
      private long lastSeen;
      private int count;

      private Counter(String world, int x, int y, int z, String type, long now) {
         this.world = world;
         this.x = x;
         this.y = y;
         this.z = z;
         this.type = type;
         this.reset(now);
      }

      private void reset(long now) {
         this.windowStarted = now;
         this.lastSeen = now;
         this.count = 0;
      }
   }
}
