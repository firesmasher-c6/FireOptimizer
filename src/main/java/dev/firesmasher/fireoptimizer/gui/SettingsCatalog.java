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

package dev.firesmasher.fireoptimizer.gui;

import java.util.List;

/** Every setting the menu can edit, grouped into the pages of the Settings dialog. */
public final class SettingsCatalog {
   public record Category(String id, List<Field> fields) {
   }

   public static final List<Category> CATEGORIES = List.of(
      new Category(
         "optimizer",
         List.of(
            Field.toggle("auto", "auto-optimization.enabled"),
            Field.choice("profile", "optimization-profiles.active", "BALANCED", "PERFORMANCE", "EXTREME", "CUSTOM"),
            Field.toggle("protection", "protection.enabled"),
            Field.toggle("protection-redstone", "protection.redstone-on-critical"),
            Field.toggle("entity-governor", "entity-governor.enabled"),
            Field.integer("mobs-per-world", "entity-governor.limits.mobs-per-world", 0, 2000, 25),
            Field.integer("items-per-world", "entity-governor.limits.items-per-world", 0, 2000, 25),
            Field.toggle("safe-unloading", "chunk-governor.safe-unloading.enabled"),
            Field.integer("max-chunks", "chunk-governor.max-loaded-chunks-per-world", 0, 20000, 250),
            Field.toggle("item-cleanup", "item-cleanup.enabled")
         )
      ),
      new Category(
         "detection",
         List.of(
            Field.toggle("enabled", "lag-detection.enabled"),
            Field.toggle("tps-protection", "lag-detection.automatic-tps-protection.enabled"),
            Field.decimal("tps-threshold", "lag-detection.automatic-tps-protection.threshold", 10.0, 20.0, 0.5),
            Field.toggle("farm-protection", "lag-detection.farm-protection.enabled"),
            Field.choice("punishment", "lag-detection.punishment.action", "ALERT", "KICK", "BAN"),
            Field.decimal("confidence", "lag-detection.punishment.minimum-confidence", 0.5, 1.0, 0.05),
            Field.toggle("detect-tnt", "lag-detection.extra-detectors.tnt"),
            Field.toggle("detect-falling", "lag-detection.extra-detectors.falling-blocks"),
            Field.toggle("detect-fluids", "lag-detection.extra-detectors.fluids"),
            Field.toggle("detect-deaths", "lag-detection.extra-detectors.deaths"),
            Field.toggle("detect-crafters", "lag-detection.extra-detectors.crafters"),
            Field.integer("scan-ticks", "lag-detection.scan-interval-ticks", 1, 40, 1)
         )
      ),
      new Category(
         "freeze",
         List.of(
            Field.toggle("enabled", "freeze.enabled"),
            Field.toggle("persist", "freeze.persist"),
            Field.toggle("auto-freeze", "freeze.auto-freeze"),
            Field.toggle("auto-unfreeze", "freeze.auto-unfreeze"),
            Field.integer("unfreeze-after", "freeze.auto-unfreeze-duration-seconds", 300, 86400, 300),
            Field.integer("min-components", "freeze.minimum-component-blocks", 3, 50, 1),
            Field.integer("min-scans", "freeze.minimum-confirmation-scans", 1, 10, 1)
         )
      ),
      new Category(
         "mobs",
         List.of(
            Field.toggle("enabled", "fireoptimizer.mob-limiter.enabled"),
            Field.integer("per-chunk", "fireoptimizer.mob-limiter.max-mobs-per-chunk", 5, 200, 5),
            Field.integer("same-type", "fireoptimizer.mob-limiter.max-same-type-per-chunk", 5, 100, 5),
            Field.toggle("skip-named", "fireoptimizer.mob-limiter.skip-named-mobs")
         )
      ),
      new Category(
         "tuning",
         List.of(
            Field.toggle("ai-culling", "fireoptimizer.mob-ai-culling.enabled"),
            Field.integer("ai-radius", "fireoptimizer.mob-ai-culling.active-radius", 16, 128, 8),
            Field.toggle("ai-under-load", "fireoptimizer.mob-ai-culling.only-under-load"),
            Field.toggle("distance", "fireoptimizer.dynamic-distance.enabled"),
            Field.choice("distance-level", "fireoptimizer.dynamic-distance.trigger-level", "ELEVATED", "CRITICAL"),
            Field.integer("distance-value", "fireoptimizer.dynamic-distance.simulation-distance", 2, 12, 1),
            Field.toggle("hopper-protection", "redstone.hopper-protection.enabled"),
            Field.toggle("arrow-cleanup", "fireoptimizer.arrow-cleanup.enabled"),
            Field.toggle("tnt-compression", "fireoptimizer.tnt-compression.enabled"),
            Field.toggle("entity-minimizer", "fireoptimizer.entity-minimizer.enabled"),
            Field.integer("arrow-age", "fireoptimizer.arrow-cleanup.max-age-seconds", 10, 600, 10),
            Field.toggle("gravity", "fireoptimizer.gravity-optimizer.enabled"),
            Field.integer("gravity-chunk", "fireoptimizer.gravity-optimizer.falling-blocks.max-per-chunk", 8, 256, 4),
            Field.integer("gravity-world", "fireoptimizer.gravity-optimizer.falling-blocks.max-per-world", 50, 5000, 50),
            Field.toggle("tnt-blasts", "fireoptimizer.gravity-optimizer.tnt-explosions.enabled")
         )
      ),
      new Category(
         "extras",
         List.of(
            Field.toggle("spawner", "fireoptimizer.extras.spawner-throttle.enabled"),
            Field.integer("spawner-mobs", "fireoptimizer.extras.spawner-throttle.max-nearby-mobs", 1, 100, 1),
            Field.toggle("villagers", "fireoptimizer.extras.villager-lobotomizer.enabled"),
            Field.toggle("vehicles", "fireoptimizer.extras.vehicle-limiter.enabled"),
            Field.integer("vehicles-chunk", "fireoptimizer.extras.vehicle-limiter.max-per-chunk", 1, 100, 1),
            Field.toggle("pearls", "fireoptimizer.extras.pearl-guard.enabled"),
            Field.toggle("decorations", "fireoptimizer.extras.decoration-limiter.enabled"),
            Field.integer("armor-stands", "fireoptimizer.extras.decoration-limiter.max-armor-stands-per-chunk", 1, 200, 1),
            Field.integer("item-frames", "fireoptimizer.extras.decoration-limiter.max-item-frames-per-chunk", 1, 200, 1),
            Field.toggle("view", "fireoptimizer.extras.view-distance-scaler.enabled"),
            Field.choice("view-level", "fireoptimizer.extras.view-distance-scaler.trigger-level", "ELEVATED", "CRITICAL"),
            Field.integer("view-value", "fireoptimizer.extras.view-distance-scaler.send-distance", 2, 32, 1),
            Field.toggle("fireballs", "fireoptimizer.extras.fireball-cleanup.enabled"),
            Field.integer("fireball-age", "fireoptimizer.extras.fireball-cleanup.max-age-seconds", 3, 300, 1),
            Field.toggle("fire", "fireoptimizer.extras.fire-throttle.enabled")
         )
      ),
      new Category(
         "smartclear",
         List.of(
            Field.toggle("enabled", "smart-clear.enabled"),
            Field.integer("threshold", "smart-clear.item-threshold", 10, 2000, 10),
            Field.integer("countdown", "smart-clear.countdown-seconds", 3, 120, 1),
            Field.integer("radius", "smart-clear.notify-radius-chunks", 0, 10, 1),
            Field.integer("cooldown", "smart-clear.cooldown-seconds", 0, 3600, 10),
            Field.toggle("keep-named", "smart-clear.keep.named-items"),
            Field.toggle("keep-enchanted", "smart-clear.keep.enchanted-items"),
            Field.toggle("keep-shulkers", "smart-clear.keep.shulker-boxes")
         )
      ),
      new Category(
         "alerts",
         List.of(
            Field.toggle("notifications", "notifications.enabled"),
            Field.toggle("detection-alerts", "notifications.detection-alerts"),
            Field.toggle("alert-message-op", "notifications.types.message-op"),
            Field.toggle("alert-broadcast", "notifications.types.broadcast"),
            Field.toggle("alert-actionbar-op", "notifications.types.actionbar-op"),
            Field.toggle("alert-actionbar-global", "notifications.types.actionbar-global"),
            Field.toggle("console-alerts", "notifications.console-alerts"),
            Field.toggle("sound", "sound-alerts.enabled")
         )
      )
   );

   private SettingsCatalog() {
   }
}
