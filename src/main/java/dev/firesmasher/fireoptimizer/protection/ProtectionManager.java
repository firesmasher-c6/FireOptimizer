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

package dev.firesmasher.fireoptimizer.protection;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import java.io.IOException;
import org.bukkit.Location;

public final class ProtectionManager {
   private final FireOptimizer plugin;
   private String currentLevel = "NORMAL";

   public ProtectionManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void evaluate(PerformanceData data) {
      if (!this.plugin.getSettings().getBoolean("protection.enabled", true)) {
         this.currentLevel = "DISABLED";
      } else {
         double warningTps = this.plugin.getSettings().getDouble("protection.thresholds.warning-tps", 18.0);
         double criticalTps = this.plugin.getSettings().getDouble("protection.thresholds.critical-tps", 15.0);
         double warningMspt = this.plugin.getSettings().getDouble("protection.thresholds.warning-mspt", 55.0);
         double criticalMspt = this.plugin.getSettings().getDouble("protection.thresholds.critical-mspt", 90.0);
         String next = !(data.tps1m() <= criticalTps) && !(data.mspt() >= criticalMspt)
            ? (!(data.tps1m() <= warningTps) && !(data.mspt() >= warningMspt) ? "NORMAL" : "WARNING")
            : "CRITICAL";
         if (!next.equals(this.currentLevel)) {
            this.currentLevel = next;
         }
      }
   }

   public boolean enabled() {
      return this.plugin.getSettings().getBoolean("protection.enabled", true);
   }

   public boolean bypassed(Location location) {
      return this.plugin.getEntityGovernor().bypassed(location);
   }

   public String level() {
      return this.enabled() ? this.currentLevel : "DISABLED";
   }

   public void setEnabled(boolean enabled) {
      this.plugin.getSettings().set("protection.enabled", enabled);

      try {
         this.plugin.getDataManager().save("config.yml");
      } catch (IOException exception) {
         throw new IllegalStateException("Could not save protection setting.", exception);
      }

      if (!enabled) {
         this.currentLevel = "DISABLED";
      }
   }

   public boolean redstoneRestrictedByPerformance() {
      return this.enabled() && this.plugin.getSettings().getBoolean("protection.redstone-on-critical", true) && "CRITICAL".equals(this.currentLevel);
   }
}
