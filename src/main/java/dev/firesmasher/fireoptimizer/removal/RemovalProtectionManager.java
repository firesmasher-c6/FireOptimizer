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
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

public final class RemovalProtectionManager {
   private final FireOptimizer plugin;
   private final AtomicBoolean worldGuardWarningLogged = new AtomicBoolean();

   public RemovalProtectionManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public boolean canModify(Block block) {
      if (block == null) {
         return false;
      }

      if (!this.insideConfiguredRegion(block.getLocation()) && !this.protectedByWorldGuard(block.getLocation())) {
         if (!this.plugin.getSettings().getBoolean("removal-protection.enabled", true)) {
            return true;
         }

         List<String> worlds = this.plugin.getSettings().getStringList("removal-protection.whitelisted-worlds");
         if (!worlds.isEmpty() && !worlds.contains(block.getWorld().getName())) {
            return false;
         }

         List<String> protectedTypes = this.plugin.getSettings().getStringList("removal-protection.protected-block-types");
         return protectedTypes.stream().anyMatch(type -> type.equalsIgnoreCase(block.getType().name()))
            ? false
            : !this.plugin.getSettings().getBoolean("removal-protection.admin-bypass", true) || !this.hasNearbyBypass(block.getLocation());
      } else {
         return false;
      }
   }

   private boolean hasNearbyBypass(Location location) {
      int radius = Math.max(0, this.plugin.getSettings().getInt("redstone.bypass-radius", 16));
      double radiusSquared = (double)radius * radius;

      for (Player player : location.getWorld().getNearbyPlayers(location, radius)) {
         if (player.hasPermission("fireoptimizer.bypass") && player.getLocation().distanceSquared(location) <= radiusSquared) {
            return true;
         }
      }

      return false;
   }

   private boolean insideConfiguredRegion(Location location) {
      for (String value : this.plugin.getSettings().getStringList("removal-protection.protected-regions")) {
         String[] parts = value.split(":", 2);
         if (parts.length == 2 && parts[0].equals(location.getWorld().getName())) {
            String[] bounds = parts[1].split("\\|", 2);
            if (bounds.length != 2) {
               this.plugin.getLogger().warning("Invalid protected region '" + value + "'; expected world:minX,minY,minZ|maxX,maxY,maxZ.");
            } else {
               try {
                  int[] minimum = coordinates(bounds[0]);
                  int[] maximum = coordinates(bounds[1]);
                  if (within(location.getBlockX(), minimum[0], maximum[0])
                     && within(location.getBlockY(), minimum[1], maximum[1])
                     && within(location.getBlockZ(), minimum[2], maximum[2])) {
                     return true;
                  }
               } catch (IllegalArgumentException exception) {
                  this.plugin.getLogger().warning("Invalid protected region '" + value + "'; expected world:minX,minY,minZ|maxX,maxY,maxZ.");
               }
            }
         }
      }

      return false;
   }

   private boolean protectedByWorldGuard(Location location) {
      if (this.plugin.getServer().getPluginManager().getPlugin("WorldGuard") == null) {
         return false;
      }

      try {
         ClassLoader loader = this.plugin.getClass().getClassLoader();
         Class<?> worldGuard = Class.forName("com.sk89q.worldguard.WorldGuard", false, loader);
         Object instance = worldGuard.getMethod("getInstance").invoke(null);
         Object platform = worldGuard.getMethod("getPlatform").invoke(instance);
         Object container = platform.getClass().getMethod("getRegionContainer").invoke(platform);
         Object query = container.getClass().getMethod("createQuery").invoke(container);
         Class<?> adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter", false, loader);
         Object adapted = adapter.getMethod("adapt", Location.class).invoke(null, location);
         Method applicable = query.getClass().getMethod("getApplicableRegions", Class.forName("com.sk89q.worldedit.util.Location", false, loader));
         Object set = applicable.invoke(query, adapted);
         Object regions = set.getClass().getMethod("getRegions").invoke(set);
         return !((Collection)regions).isEmpty();
      } catch (ReflectiveOperationException | ClassCastException exception) {
         if (this.worldGuardWarningLogged.compareAndSet(false, true)) {
            this.plugin.getLogger().log(Level.SEVERE, "WorldGuard is installed but its region query failed. Automatic block changes are denied.", exception);
         }

         return true;
      }
   }

   private static int[] coordinates(String value) {
      String[] parts = value.split(",");
      if (parts.length != 3) {
         throw new IllegalArgumentException("Expected 3 coordinates.");
      } else {
         return new int[]{Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), Integer.parseInt(parts[2].trim())};
      }
   }

   private static boolean within(int value, int first, int second) {
      return value >= Math.min(first, second) && value <= Math.max(first, second);
   }
}
