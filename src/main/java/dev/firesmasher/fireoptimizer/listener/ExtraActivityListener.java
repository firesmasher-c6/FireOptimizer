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

package dev.firesmasher.fireoptimizer.listener;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import org.bukkit.Location;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.entity.Player;

/** Feeds the extra lag-machine detectors: TNT, falling blocks, fluid flow, mob deaths and crafters. */
public final class ExtraActivityListener implements Listener {
   private static final long REFRESH_MILLIS = 2000L;
   private final FireOptimizer plugin;
   private volatile boolean tnt = true;
   private volatile boolean falling = true;
   private volatile boolean fluids = false;
   private volatile boolean deaths = true;
   private volatile boolean crafters = true;
   private volatile boolean master = true;
   private volatile boolean fluidsAllowed = true;
   private long refreshedAt;

   public ExtraActivityListener(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private void refresh() {
      long now = System.currentTimeMillis();
      if (now - this.refreshedAt < REFRESH_MILLIS) {
         return;
      }

      this.refreshedAt = now;
      org.bukkit.configuration.file.FileConfiguration config = this.plugin.getSettings();
      this.master = config.getBoolean("lag-detection.enabled", true);
      this.tnt = config.getBoolean("lag-detection.extra-detectors.tnt", true);
      this.falling = config.getBoolean("lag-detection.extra-detectors.falling-blocks", true);
      this.fluids = config.getBoolean("lag-detection.extra-detectors.fluids", false);
      boolean onlyUnderLoad = config.getBoolean("lag-detection.extra-detectors.fluids-only-under-load", true);
      double[] tps = dev.firesmasher.fireoptimizer.util.Sched.tps();
      this.fluidsAllowed = !onlyUnderLoad || tps.length == 0 || tps[0] < 19.0;
      this.deaths = config.getBoolean("lag-detection.extra-detectors.deaths", true);
      this.crafters = config.getBoolean("lag-detection.extra-detectors.crafters", true);
   }

   private void record(String type, Location location) {
      this.plugin.getLagDetectionManager().recordActivity(type, location);
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onExplode(EntityExplodeEvent event) {
      this.refresh();
      if (this.master && this.tnt && event.getEntity() instanceof TNTPrimed) {
         this.record("tnt-activity", event.getLocation());
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onFallingBlock(EntityChangeBlockEvent event) {
      this.refresh();
      if (this.master && this.falling && event.getEntity() instanceof FallingBlock) {
         this.record("falling-block-activity", event.getBlock().getLocation());
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onFluid(BlockFromToEvent event) {
      this.refresh();
      if (this.master && this.fluids && this.fluidsAllowed && event.getBlock().isLiquid()) {
         this.record("fluid-activity", event.getBlock().getLocation());
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onDeath(EntityDeathEvent event) {
      this.refresh();
      if (this.master && this.deaths && !(event.getEntity() instanceof Player)) {
         this.record("death-activity", event.getEntity().getLocation());
      }
   }

   @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
   public void onCrafter(CrafterCraftEvent event) {
      this.refresh();
      if (this.master && this.crafters) {
         this.record("crafter-activity", event.getBlock().getLocation());
      }
   }
}
