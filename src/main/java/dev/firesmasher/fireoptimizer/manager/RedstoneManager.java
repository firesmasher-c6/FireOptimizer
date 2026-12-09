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
import dev.firesmasher.fireoptimizer.detector.RedstoneDetector;
import dev.firesmasher.fireoptimizer.monitor.RedstoneMonitor;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

public final class RedstoneManager {
   private final FireOptimizer plugin;
   private final RedstoneDetector detector;
   private final RedstoneMonitor monitor;
   /** world name -> true when redstone is switched off there by configuration. Cleared whenever a setting changes. */
   private final Map<String, Boolean> worldDisabled = new ConcurrentHashMap<>();

   public RedstoneManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.detector = new RedstoneDetector(plugin);
      this.monitor = new RedstoneMonitor(this.detector);
   }

   public void record(Block block) {
      this.detector.record(block);
      this.plugin.getStatisticsManager().recordRedstone();
   }

   public boolean isHot(Location location) {
      return this.detector.isHot(location);
   }

   public boolean enabled() {
      return this.plugin.getConfiguration("config.yml").getBoolean("redstone.enabled", true);
   }

   public boolean enabled(String worldName) {
      if (worldName != null && !worldName.isBlank()) {
         String path = "redstone.worlds." + worldName + ".enabled";
         return this.plugin.getSettings().contains(path)
            ? this.plugin.getSettings().getBoolean(path)
            : this.plugin.getSettings().getStringList("redstone.world-exceptions").contains(worldName) || this.enabled();
      } else {
         return this.enabled();
      }
   }

   public void setEnabled(boolean enabled) {
      this.plugin.getConfiguration("config.yml").set("redstone.enabled", enabled);
      this.persist("global redstone state");
   }

   /** Overrides one world; {@code null} removes the override so the world follows the global switch again. */
   public void setWorldEnabled(String worldName, Boolean enabled) {
      if (worldName != null && !worldName.isBlank() && this.plugin.getServer().getWorld(worldName) != null) {
         this.plugin.getSettings().set("redstone.worlds." + worldName + ".enabled", enabled);
         if (enabled == null && this.plugin.getSettings().getConfigurationSection("redstone.worlds." + worldName) != null
            && this.plugin.getSettings().getConfigurationSection("redstone.worlds." + worldName).getKeys(false).isEmpty()) {
            this.plugin.getSettings().set("redstone.worlds." + worldName, null);
         }

         this.persist("redstone control for " + worldName);
      } else {
         throw new IllegalArgumentException("World must name a currently loaded world.");
      }
   }

   /**
    * Applies the global switch and every per-world switch in one save. A world whose wanted state equals the new global
    * state simply follows it (its override is removed); a world that differs gets an explicit override.
    */
   public void apply(boolean global, Map<String, Boolean> wantedByWorld) {
      FileConfiguration settings = this.plugin.getSettings();
      settings.set("redstone.enabled", global);
      wantedByWorld.forEach((world, wanted) -> {
         if (this.plugin.getServer().getWorld(world) != null) {
            settings.set("redstone.worlds." + world + ".enabled", wanted == global ? null : wanted);
            ConfigurationSection section = settings.getConfigurationSection("redstone.worlds." + world);
            if (section != null && section.getKeys(false).isEmpty()) {
               settings.set("redstone.worlds." + world, null);
            }
         }
      });
      this.persist("redstone settings");
   }

   /** Drops cached per-world state; call after any change to the redstone section of config.yml. */
   public void invalidate() {
      this.worldDisabled.clear();
   }

   private void persist(String what) {
      this.invalidate();

      try {
         this.plugin.getDataManager().save("config.yml");
      } catch (IOException exception) {
         throw new IllegalStateException("Could not persist " + what + ".", exception);
      }
   }

   /** True when FireOptimizer is currently holding redstone back at this location (switched off or paused under load). */
   public boolean isRestricted(Location location) {
      return this.shouldBlock(location);
   }

   /**
    * The hot path used by the redstone listeners, so the common case (nothing switched off, server healthy) costs two
    * lookups and no player scan.
    */
   public boolean shouldBlock(Location location) {
      if (location == null || location.getWorld() == null) {
         return false;
      }

      boolean pausedByLoad = this.plugin.getProtectionManager().redstoneRestrictedByPerformance();
      if (!pausedByLoad && !this.isWorldDisabled(location.getWorld().getName())) {
         return false;
      }

      return !this.isConfiguredException(location) && !this.isBypassed(location);
   }

   /** Redstone switched off by configuration here (global or per-world), ignoring load protection. */
   public boolean isRedstoneDisabled(Location location) {
      if (location == null || location.getWorld() == null) {
         return false;
      }

      return this.isWorldDisabled(location.getWorld().getName()) && !this.isConfiguredException(location) && !this.isBypassed(location);
   }

   public boolean isWorldDisabled(String worldName) {
      return this.worldDisabled.computeIfAbsent(worldName, name -> {
         String worldPath = "redstone.worlds." + name + ".enabled";
         if (this.plugin.getSettings().contains(worldPath)) {
            return !this.plugin.getSettings().getBoolean(worldPath);
         }

         if (this.plugin.getSettings().getStringList("redstone.world-exceptions").contains(name)) {
            return false;
         }

         return !this.enabled();
      });
   }

   private boolean isConfiguredException(Location location) {
      String material = location.getBlock().getType().name();
      return this.plugin.getSettings().getStringList("redstone.exceptions.materials").stream().anyMatch(value -> value.equalsIgnoreCase(material));
   }

   public boolean isBypassed(Location location) {
      if (location != null && location.getWorld() != null) {
         int radius = Math.max(0, this.plugin.getConfiguration("config.yml").getInt("redstone.bypass-radius", 16));
         double radiusSquared = (double)radius * radius;

         for (Player player : location.getWorld().getNearbyPlayers(location, radius)) {
            String permission = this.plugin.getSettings().getString("redstone.admin-bypass-permission", "fireoptimizer.bypass");
            if (player.hasPermission(permission) && player.getLocation().distanceSquared(location) <= radiusSquared) {
               return true;
            }
         }

         return false;
      } else {
         return false;
      }
   }

   public Map<String, Integer> hotspots() {
      return this.monitor.hotChunks();
   }

   public RedstoneDetector detector() {
      return this.detector;
   }

   public RedstoneMonitor monitor() {
      return this.monitor;
   }

   public int cleanupExpired() {
      return this.detector.cleanupExpired();
   }
}
