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
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import dev.firesmasher.fireoptimizer.util.Sched;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** /fireoptimizer bar - a live TPS / MSPT / RAM boss bar, toggled per player. */
final class PerformanceBar {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final FireOptimizer plugin;
    private final Map<UUID, BossBar> viewers = new HashMap<>();
    private Sched.Handle task;

    PerformanceBar(FireOptimizer plugin) {
        this.plugin = plugin;
    }

    void start() {
        reload();
    }

    void reload() {
        stopTask();
        long interval = Math.max(10L, plugin.getConfiguration("config.yml")
                .getLong("fireoptimizer.performance-bar.update-ticks", 20L));
        task = Sched.timer(this.plugin, this::update, interval, interval);
    }

    void stop() {
        stopTask();
        for (Map.Entry<UUID, BossBar> e : viewers.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p != null) p.hideBossBar(e.getValue());
        }
        viewers.clear();
    }

    private void stopTask() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    void toggle(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getMessageManager().prefixedComponent("bar.player-only", Map.of()));
            return;
        }
        BossBar existing = viewers.remove(player.getUniqueId());
        if (existing != null) {
            player.hideBossBar(existing);
            player.sendMessage(plugin.getMessageManager().prefixedComponent("bar.disabled", Map.of()));
            return;
        }
        BossBar bar = BossBar.bossBar(Component.empty(), 1.0f, BossBar.Color.BLUE, overlay());
        viewers.put(player.getUniqueId(), bar);
        refresh(bar);
        player.showBossBar(bar);
        player.sendMessage(plugin.getMessageManager().prefixedComponent("bar.enabled", Map.of()));
    }

    private void update() {
        Iterator<Map.Entry<UUID, BossBar>> it = viewers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BossBar> e = it.next();
            if (Bukkit.getPlayer(e.getKey()) == null) {
                it.remove();
                continue;
            }
            refresh(e.getValue());
        }
    }

    private BossBar.Overlay overlay() {
        String name = plugin.getConfiguration("config.yml").getString("fireoptimizer.performance-bar.overlay", "PROGRESS");
        try {
            return BossBar.Overlay.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return BossBar.Overlay.PROGRESS;
        }
    }

    private BossBar.Color barColor(String level, BossBar.Color fallback) {
        String name = plugin.getConfiguration("config.yml").getString("fireoptimizer.performance-bar.bar-colors." + level, fallback.name());
        try {
            return BossBar.Color.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private void refresh(BossBar bar) {
        FileConfiguration cfg = plugin.getConfiguration("config.yml");
        double tps = Math.min(20.0, dev.firesmasher.fireoptimizer.util.Sched.tps()[0]);
        double mspt = dev.firesmasher.fireoptimizer.util.Sched.mspt();
        Runtime rt = Runtime.getRuntime();
        long used = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        long max = rt.maxMemory() / 1048576L;

        String level = tps >= cfg.getDouble("fireoptimizer.performance-bar.good-tps", 18.5) ? "good"
                : tps >= cfg.getDouble("fireoptimizer.performance-bar.warn-tps", 15.0) ? "warn" : "bad";
        String color = cfg.getString("fireoptimizer.performance-bar.colors." + level, "white");
        bar.name(MM.deserialize(plugin.getMessageManager().format("bar.format", Map.of(
                "color", color,
                "tps", String.format(Locale.US, "%.1f", tps),
                "mspt", String.format(Locale.US, "%.1f", mspt),
                "used", used,
                "max", max))));
        bar.progress((float) Math.max(0.0, Math.min(1.0, tps / 20.0)));
        bar.color(level.equals("good") ? barColor(level, BossBar.Color.BLUE)
                : level.equals("warn") ? barColor(level, BossBar.Color.YELLOW) : barColor(level, BossBar.Color.RED));
    }
}
