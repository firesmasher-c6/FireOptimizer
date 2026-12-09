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
import dev.firesmasher.fireoptimizer.detector.PerformanceDetector;
import dev.firesmasher.fireoptimizer.model.OptimizationLevel;
import dev.firesmasher.fireoptimizer.model.OptimizationProfile;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;
import java.io.IOException;
import java.util.Objects;

public final class AutoOptimizationManager {
   private final FireOptimizer plugin;
   private final PerformanceDetector detector;
   private OptimizationLevel level = OptimizationLevel.NORMAL;
   private OptimizationProfile profile;

   public AutoOptimizationManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.detector = new PerformanceDetector(plugin);
      this.profile = OptimizationProfile.parse(plugin.getSettings().getString("optimization-profiles.active", "BALANCED"));
   }

   public OptimizationLevel evaluate(PerformanceData data) {
      OptimizationLevel next = OptimizationLevel.NORMAL;
      if (this.enabled()) {
         String severity = this.detector.severity(data);
         if (severity.equals("CRITICAL")) {
            next = OptimizationLevel.CRITICAL;
         } else if (severity.equals("WARNING")) {
            next = OptimizationLevel.ELEVATED;
         }
      }

      if (this.level != next) {
         this.level = next;
         this.plugin
            .getLogger()
            .info(
               "Adaptive optimization profile changed to "
                  + this.level
                  + " (TPS "
                  + PerformanceUtils.format(data.tps1m())
                  + ", MSPT "
                  + PerformanceUtils.format(data.mspt())
                  + ")."
            );
      }

      return this.level;
   }

   public OptimizationLevel level() {
      return this.level;
   }

   private double cachedScale = 1.0;
   private long scaleAt;
   private Object scaleLevel;
   private Object scaleProfile;

   public int scaledLimit(int limit) {
      long now = System.currentTimeMillis();
      if (now - this.scaleAt >= 1000L || this.scaleLevel != this.level || this.scaleProfile != this.profile) {
         this.scaleAt = now;
         this.scaleLevel = this.level;
         this.scaleProfile = this.profile;
         double pressureScale = switch (this.level) {
            case NORMAL -> 1.0;
            case ELEVATED -> this.plugin.getConfiguration("config.yml").getDouble("auto-optimization.adaptive.elevated-threshold-scale", 0.75);
            case CRITICAL -> this.plugin.getConfiguration("config.yml").getDouble("auto-optimization.adaptive.critical-threshold-scale", 0.5);
         };

         double profileScale = this.plugin
            .getSettings()
            .getDouble("optimization-profiles." + this.profile.configKey() + ".activity-threshold-scale", switch (this.profile) {
               case BALANCED -> 1.0;
               case PERFORMANCE -> 0.85;
               case EXTREME -> 0.65;
               case CUSTOM -> 1.0;
            });
         this.cachedScale = Math.max(0.1, Math.min(1.0, pressureScale * profileScale));
      }

      return Math.max(1, (int)Math.ceil(limit * this.cachedScale));
   }

   public OptimizationProfile profile() {
      return this.profile;
   }

   public void setProfile(OptimizationProfile profile) {
      this.profile = Objects.requireNonNull(profile, "profile");
      this.plugin.getSettings().set("optimization-profiles.active", profile.name());

      try {
         this.plugin.getDataManager().save("config.yml");
      } catch (IOException exception) {
         throw new IllegalStateException("Could not save optimization profile.", exception);
      }
   }

   public double workScale() {
      return Math.max(
         0.1, Math.min(1.0, this.plugin.getSettings().getDouble("optimization-profiles." + this.profile.configKey() + ".work-scale", switch (this.profile) {
            case BALANCED -> 1.0;
            case PERFORMANCE -> 0.8;
            case EXTREME -> 0.55;
            case CUSTOM -> 1.0;
         }))
      );
   }

   public void setEnabled(boolean enabled) {
      this.plugin.getConfiguration("config.yml").set("auto-optimization.enabled", enabled);

      try {
         this.level = OptimizationLevel.NORMAL;
         this.plugin.getDataManager().save("config.yml");
      } catch (IOException exception) {
         throw new IllegalStateException("Could not save auto-mode setting.", exception);
      }
   }

   public boolean enabled() {
      return this.plugin.getConfiguration("config.yml").getBoolean("auto-optimization.enabled", true);
   }
}
