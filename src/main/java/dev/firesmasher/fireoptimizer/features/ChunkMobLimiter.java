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
import org.bukkit.Chunk;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/** Cancels spawns in chunks that already hold too many mobs (naturals, spawners, breeding, ...). */
final class ChunkMobLimiter implements Listener {

    private final FireOptimizer plugin;
    private boolean enabled;
    private int maxPerChunk;
    private int maxSameType;
    private boolean skipNamed;
    private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    private final Set<SpawnReason> reasons = EnumSet.noneOf(SpawnReason.class);
    private final Set<EntityType> exempt = EnumSet.noneOf(EntityType.class);
    private final java.util.Map<java.util.UUID, java.util.Map<Long, Counts>> cache = new java.util.concurrent.ConcurrentHashMap<>();

    private static final class Counts {
        private final int tick;
        private int total;
        private final java.util.Map<EntityType, Integer> byType = new java.util.EnumMap<>(EntityType.class);

        private Counts(int tick) {
            this.tick = tick;
        }
    }

    ChunkMobLimiter(FireOptimizer plugin) {
        this.plugin = plugin;
    }

    void reload() {
        FileConfiguration cfg = plugin.getConfiguration("config.yml");
        enabled = cfg.getBoolean("fireoptimizer.mob-limiter.enabled", true);
        maxPerChunk = Math.max(1, cfg.getInt("fireoptimizer.mob-limiter.max-mobs-per-chunk", 60));
        maxSameType = Math.max(1, cfg.getInt("fireoptimizer.mob-limiter.max-same-type-per-chunk", 30));
        skipNamed = cfg.getBoolean("fireoptimizer.mob-limiter.skip-named-mobs", true);
        disabledWorlds.clear();
        for (String world : cfg.getStringList("fireoptimizer.mob-limiter.disabled-worlds")) {
            disabledWorlds.add(world.toLowerCase(Locale.ROOT));
        }
        reasons.clear();
        for (String name : cfg.getStringList("fireoptimizer.mob-limiter.spawn-reasons")) {
            try {
                reasons.add(SpawnReason.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("mob-limiter: unknown spawn reason '" + name + "'");
            }
        }
        exempt.clear();
        cache.clear();
        for (String name : cfg.getStringList("fireoptimizer.mob-limiter.exempt-types")) {
            try {
                exempt.add(EntityType.valueOf(name.toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("mob-limiter: unknown entity type '" + name + "'");
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpawn(CreatureSpawnEvent event) {
        if (!enabled || !reasons.contains(event.getSpawnReason())) return;
        LivingEntity spawned = event.getEntity();
        if (exempt.contains(spawned.getType())) return;
        if (skipNamed && spawned.customName() != null) return;
        if (disabledWorlds.contains(spawned.getWorld().getName())) return;

        Chunk chunk = spawned.getLocation().getChunk();
        long key = ((long)chunk.getX() << 32) ^ (chunk.getZ() & 0xFFFFFFFFL);
        java.util.Map<Long, Counts> perWorld = cache.computeIfAbsent(chunk.getWorld().getUID(), id -> new java.util.concurrent.ConcurrentHashMap<>());
        int now = dev.firesmasher.fireoptimizer.util.Sched.tick();
        Counts counts = perWorld.get(key);
        if (counts == null || now - counts.tick >= 20) {
            // Re-counting walks every entity in the chunk, so do it at most once a second per chunk.
            counts = new Counts(now);
            for (Entity other : chunk.getEntities()) {
                if (other == spawned || other instanceof Player || !(other instanceof LivingEntity)) continue;
                counts.total++;
                counts.byType.merge(other.getType(), 1, Integer::sum);
            }
            if (perWorld.size() > 2048) perWorld.clear();
            perWorld.put(key, counts);
        }
        int total = counts.total;
        int same = counts.byType.getOrDefault(spawned.getType(), 0);
        if (total >= maxPerChunk || same >= maxSameType) {
            event.setCancelled(true);
        } else {
            counts.total++;
            counts.byType.merge(spawned.getType(), 1, Integer::sum);
        }
    }
}
