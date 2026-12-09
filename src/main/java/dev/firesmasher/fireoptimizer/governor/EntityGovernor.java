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

package dev.firesmasher.fireoptimizer.governor;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

public final class EntityGovernor {
   private final FireOptimizer plugin;

   public EntityGovernor(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private final java.util.Map<String, Integer> limitCache = new java.util.HashMap<>();
   private long limitsAt;
   private boolean governorEnabled = true;

   public boolean allowNaturalMobSpawn(Location location, int currentMobCount) {
      org.bukkit.World world = location.getWorld();
      if (world == null) {
         return true;
      }

      long now = System.currentTimeMillis();
      if (now - this.limitsAt >= 1000L) {
         this.limitsAt = now;
         this.limitCache.clear();
         this.governorEnabled = this.plugin.getSettings().getBoolean("entity-governor.enabled", true);
      }

      if (!this.governorEnabled) {
         return true;
      }

      String name = world.getName();
      Integer cached = this.limitCache.get(name);
      if (cached == null) {
         String path = "entity-governor.world-limits." + name + ".mobs";
         cached = Math.max(0, this.plugin.getSettings().getInt(path, this.plugin.getSettings().getInt("entity-governor.limits.mobs-per-world", 500)));
         this.limitCache.put(name, cached);
      }

      int limit = cached;
      if (limit == 0 || currentMobCount < limit) {
         return true;
      }

      // Over the limit: only now pay for the nearby-player bypass check.
      return this.bypassed(location);
   }

   public boolean bypassed(Location location) {
      if (location != null && location.getWorld() != null) {
         int radius = Math.max(0, this.plugin.getSettings().getInt("protection.bypass-radius", 16));
         double radiusSquared = (double)radius * radius;

         for (Player player : location.getWorld().getNearbyPlayers(location, radius)) {
            if (player.hasPermission("fireoptimizer.bypass") && player.getLocation().distanceSquared(location) <= radiusSquared) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public Map<String, EntityGovernor.Overload> inspect(PerformanceData data) {
      Map<String, EntityGovernor.Overload> result = new HashMap<>();
      if (!this.plugin.getSettings().getBoolean("entity-governor.enabled", true)) {
         return Map.of();
      }

      for (Entry<String, PerformanceData.WorldPerformance> entry : data.worlds().entrySet()) {
         String world = entry.getKey();
         PerformanceData.WorldPerformance stats = entry.getValue();
         this.addIfExceeded(result, world, "mobs", stats.mobs(), this.limit(world, "mobs", "entity-governor.limits.mobs-per-world", 500));
         this.addIfExceeded(result, world, "items", stats.items(), this.limit(world, "items", "entity-governor.limits.items-per-world", 300));
         this.addIfExceeded(
            result, world, "projectiles", stats.projectiles(), this.limit(world, "projectiles", "entity-governor.limits.projectiles-per-world", 200)
         );
         this.addIfExceeded(result, world, "villagers", stats.villagers(), this.limit(world, "villagers", "entity-governor.limits.villagers-per-world", 100));
      }

      return Map.copyOf(result);
   }

   public boolean isProtected(Entity entity) {
      if (entity == null) {
         return true;
      } else {
         return !(entity instanceof Player) && entity.getCustomName() == null && !entity.isPersistent()
            ? this.plugin.getSettings().getStringList("entity-governor.protected-entities").contains(entity.getType().name())
            : true;
      }
   }

   private int limit(String world, String category, String generalPath, int fallback) {
      int configured = Math.max(
         0, this.plugin.getSettings().getInt("entity-governor.world-limits." + world + "." + category, this.plugin.getSettings().getInt(generalPath, fallback))
      );
      return configured == 0 ? 0 : this.plugin.getAutoOptimizationManager().scaledLimit(configured);
   }

   private void addIfExceeded(Map<String, EntityGovernor.Overload> output, String world, String category, int count, int limit) {
      if (limit > 0 && count >= limit) {
         output.put(world + ":" + category, new EntityGovernor.Overload(world, category, count, limit));
      }
   }

   public record Overload(String world, String category, int count, int limit) {
   }
}
