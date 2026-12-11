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

package dev.firesmasher.fireoptimizer.optimizer;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.LagReport;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import dev.firesmasher.fireoptimizer.util.Sched;

public final class ChunkOptimizer {
   private static final Set<String> EVENT_MITIGATION_TYPES = Set.of("redstone-clock", "hopper-clock", "piston-activity");
   private final FireOptimizer plugin;
   private final Map<String, Long> mitigatedChunks = new java.util.concurrent.ConcurrentHashMap<>();
   private final Map<String, Sched.Handle> rechecks = new java.util.concurrent.ConcurrentHashMap<>();

   public ChunkOptimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public Map<String, Integer> loadedChunksByWorld() {
      return this.plugin.getChunkManager().loadedByWorld();
   }

   public int configuredChunkLoadLimit() {
      return Math.max(1, this.plugin.getConfiguration("lag-detection.yml").getInt("chunks.max-loads-per-window", 40));
   }

   public String mitigate(LagReport.Source source) {
      if (!EVENT_MITIGATION_TYPES.contains(source.detectionType())) {
         return "No safe event-level mitigation is available for " + source.detectionType();
      }

      ConfigurationSection config = this.plugin.getConfiguration("config.yml").getConfigurationSection("chunk-optimizer.safe-event-mitigation");
      if (config != null && config.getBoolean("enabled", true)) {
         long durationSeconds = Math.max(1L, config.getLong("duration-seconds", 20L));
         long expiry = System.currentTimeMillis() + durationSeconds * 1000L;
         String key = key(source.world(), source.chunkX(), source.chunkZ());
         Long activeUntil = this.mitigatedChunks.get(key);
         if (activeUntil != null && activeUntil > System.currentTimeMillis()) {
            return "Temporary event throttling already active; recheck pending";
         }

         this.mitigatedChunks.entrySet().removeIf(entry -> entry.getValue() <= System.currentTimeMillis());
         this.mitigatedChunks.put(key, expiry);
         Sched.Handle prior = this.rechecks.remove(key);
         if (prior != null) {
            prior.cancel();
         }

         Sched.Handle recheck = Sched.later(this.plugin, () -> {
            this.rechecks.remove(key);
            this.recheck(source);
         }, Math.max(20L, config.getLong("recheck-delay-seconds", 30L) * 20L));
         this.rechecks.put(key, recheck);
         return "Temporary redstone, hopper, and piston event throttling applied for " + durationSeconds + "s; recheck pending";
      } else {
         return "Automatic event mitigation is disabled";
      }
   }

   public boolean isMitigated(Location location) {
      if (location != null && location.getWorld() != null) {
         long now = System.currentTimeMillis();
         String k = key(location.getWorld().getName(), location.getBlockX() >> 4, location.getBlockZ() >> 4);
         Long until = this.mitigatedChunks.get(k);
         if (until == null) {
            return false;
         }

         if (until <= now) {
            this.mitigatedChunks.remove(k, until);
            return false;
         }

         return true;
      } else {
         return false;
      }
   }

   private void recheck(LagReport.Source original) {
      if (this.plugin.isEnabled()) {
         PerformanceData data = this.plugin.getPerformanceManager().latest();
         if (data != null) {
            boolean stillHot = this.plugin
               .getLagDetectionManager()
               .report(data)
               .sources()
               .stream()
               .anyMatch(source -> source.world().equals(original.world()) && source.chunkX() == original.chunkX() && source.chunkZ() == original.chunkZ());
            if (!stillHot) {
               this.mitigatedChunks.remove(key(original.world(), original.chunkX(), original.chunkZ()));
            }
         }
      }
   }

   private static String key(String world, int x, int z) {
      return world + ":" + x + ":" + z;
   }

   public void shutdown() {
      this.rechecks.values().forEach(Sched.Handle::cancel);
      this.rechecks.clear();
      this.mitigatedChunks.clear();
   }
}
