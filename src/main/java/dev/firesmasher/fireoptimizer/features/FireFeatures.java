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

package dev.firesmasher.fireoptimizer.features;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import org.bukkit.command.CommandSender;
import org.bukkit.event.HandlerList;

/** FireOptimizer's own features, FireOptimizer-specific features (bar, top chunks, mob limiter). */
public final class FireFeatures {

    private final FireOptimizer plugin;
    private final ChunkMobLimiter mobLimiter;
    private final PerformanceBar bar;
    private final TopChunks topChunks;
    private final ServerTuner tuner;
    private final ArrowCleaner arrows;
    private final TntCompressor tnt;
    private final EntityMinimizer minimizer;
    private final GravityOptimizer gravity;
    private final ExtraOptimizers extras;
    private final SmartClear smartClear;
    private final ArmorStandGuard armorStands;

    public FireFeatures(FireOptimizer plugin) {
        this.plugin = plugin;
        this.mobLimiter = new ChunkMobLimiter(plugin);
        this.bar = new PerformanceBar(plugin);
        this.topChunks = new TopChunks(plugin);
        this.tuner = new ServerTuner(plugin);
        this.arrows = new ArrowCleaner(plugin);
        this.tnt = new TntCompressor(plugin);
        this.minimizer = new EntityMinimizer(plugin);
        this.gravity = new GravityOptimizer(plugin);
        this.extras = new ExtraOptimizers(plugin);
        this.smartClear = new SmartClear(plugin);
        this.armorStands = new ArmorStandGuard(plugin);
    }

    public void enable() {
        plugin.getServer().getPluginManager().registerEvents(mobLimiter, plugin);
        plugin.getServer().getPluginManager().registerEvents(tuner, plugin);
        plugin.getServer().getPluginManager().registerEvents(tnt, plugin);
        plugin.getServer().getPluginManager().registerEvents(gravity, plugin);
        plugin.getServer().getPluginManager().registerEvents(extras, plugin);
        plugin.getServer().getPluginManager().registerEvents(smartClear, plugin);
        plugin.getServer().getPluginManager().registerEvents(armorStands, plugin);
        armorStands.reload();
        extras.reload();
        smartClear.reload();
        gravity.reload();
        tnt.reload();
        minimizer.reload();
        mobLimiter.reload();
        tuner.reload();
        arrows.reload();
        bar.start();
    }

    public void disable() {
        HandlerList.unregisterAll(mobLimiter);
        tuner.stop();
        arrows.stop();
        minimizer.stop();
        HandlerList.unregisterAll(tnt);
        HandlerList.unregisterAll(gravity);
        HandlerList.unregisterAll(extras);
        HandlerList.unregisterAll(smartClear);
        HandlerList.unregisterAll(armorStands);
        armorStands.stop();
        extras.stop();
        smartClear.stop();
        gravity.stop();
        HandlerList.unregisterAll(tuner);
        bar.stop();
    }

    public void reload() {
        armorStands.reload();
        extras.reload();
        smartClear.reload();
        gravity.reload();
        tnt.reload();
        minimizer.reload();
        mobLimiter.reload();
        tuner.reload();
        arrows.reload();
        bar.reload();
    }

    /** Mobs whose AI is currently switched off by mob AI culling. */
    public int sleepingMobs() {
        return tuner.sleepingMobs();
    }

    /** True while dynamic simulation distance has lowered at least one world. */
    public boolean distanceReduced() {
        return tuner.distanceReduced();
    }

    public void topChunks(CommandSender sender, String[] args) {
        topChunks.run(sender, args);
    }

    public void toggleBar(CommandSender sender) {
        bar.toggle(sender);
    }
}
