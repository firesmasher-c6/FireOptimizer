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

package dev.firesmasher.fireoptimizer.features;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** /fireoptimizer topchunks [count] - the loaded chunks with the most entities + block entities. */
final class TopChunks {

    private record Entry(World world, int x, int z, int entities, int blockEntities) {
        int score() {
            return entities + blockEntities;
        }
    }

    private final FireOptimizer plugin;

    TopChunks(FireOptimizer plugin) {
        this.plugin = plugin;
    }

    void run(CommandSender sender, String[] args) {
        FileConfiguration cfg = plugin.getConfiguration("config.yml");
        int maxCount = Math.max(1, cfg.getInt("fireoptimizer.top-chunks.max-count", 25));
        int count = Math.max(1, Math.min(maxCount, cfg.getInt("fireoptimizer.top-chunks.default-count", 10)));
        if (args.length > 1) {
            try {
                count = Math.max(1, Math.min(maxCount, Integer.parseInt(args[1])));
            } catch (NumberFormatException ignored) {
                sender.sendMessage(plugin.getMessageManager().prefixedComponent("topchunks.usage", Map.of("max", maxCount)));
                return;
            }
        }

        final int shown = count;
        java.util.Queue<Entry> found = new java.util.concurrent.ConcurrentLinkedQueue<>();
        for (World world : plugin.getServer().getWorlds()) {
            dev.firesmasher.fireoptimizer.util.Sched.forEachLoadedChunk(plugin, world, chunk -> {
                int entities = chunk.getEntities().length;
                int blockEntities = chunk.getTileEntities(false).length;
                if (entities + blockEntities > 0) {
                    found.add(new Entry(world, chunk.getX(), chunk.getZ(), entities, blockEntities));
                }
            });
        }

        if (dev.firesmasher.fireoptimizer.util.Sched.FOLIA) {
            // Chunks are read on their own region threads; give them a moment, then report.
            dev.firesmasher.fireoptimizer.util.Sched.later(plugin, () -> this.report(sender, found, shown), 20L);
        } else {
            this.report(sender, found, shown);
        }
    }

    private void report(CommandSender sender, java.util.Collection<Entry> found, int count) {
        List<Entry> all = new ArrayList<>(found);
        all.sort(Comparator.comparingInt(Entry::score).reversed());

        sender.sendMessage(plugin.getMessageManager().prefixedComponent("topchunks.title", Map.of()));
        if (all.isEmpty()) {
            sender.sendMessage(plugin.getMessageManager().component("topchunks.empty", Map.of()));
            return;
        }
        int rank = 1;
        for (Entry e : all.subList(0, Math.min(count, all.size()))) {
            sender.sendMessage(plugin.getMessageManager().component("topchunks.entry", Map.of(
                    "rank", rank++,
                    "score", e.score(),
                    "entities", e.entities(),
                    "blocks", e.blockEntities(),
                    "world", e.world().getName(),
                    "x", e.x(),
                    "z", e.z(),
                    "blockx", e.x() * 16 + 8,
                    "blockz", e.z() * 16 + 8)));
        }
    }
}
