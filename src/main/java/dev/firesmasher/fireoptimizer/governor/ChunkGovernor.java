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

package dev.firesmasher.fireoptimizer.governor;

import dev.firesmasher.fireoptimizer.util.Sched;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;

public final class ChunkGovernor {
   private final FireOptimizer plugin;
   private final Map<String, Long> activeOperations = new HashMap<>();
   private int pruneCounter;

   public ChunkGovernor(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public Map<String, Integer> loadedChunks() {
      Map<String, Integer> counts = new HashMap<>();

      for (World world : Bukkit.getWorlds()) {
         counts.put(world.getName(), dev.firesmasher.fireoptimizer.util.ChunkUtils.loadedChunks(world));
      }

      return Map.copyOf(counts);
   }

   public Map<String, Integer> overloadedWorlds() {
      Map<String, Integer> result = new HashMap<>();

      for (Entry<String, Integer> entry : this.loadedChunks().entrySet()) {
         int limit = Math.max(
            0,
            this.plugin
               .getSettings()
               .getInt("chunk-governor.world-limits." + entry.getKey(), this.plugin.getSettings().getInt("chunk-governor.max-loaded-chunks-per-world", 0))
         );
         if (limit > 0 && entry.getValue() > limit) {
            result.put(entry.getKey(), entry.getValue());
         }
      }

      return Map.copyOf(result);
   }

   private long protectionMillis = 30000L;
   private long protectionAt;

   public synchronized void markActivity(Chunk chunk) {
      if (chunk != null) {
         this.markActivity(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
      }
   }

   /** Same as {@link #markActivity(Chunk)} without fetching the Chunk object (hot path). */
   public synchronized void markActivity(org.bukkit.World world, int chunkX, int chunkZ) {
      if (world != null) {
         this.markActivity(world.getUID(), chunkX, chunkZ);
      }
   }

   private void markActivity(java.util.UUID worldId, int chunkX, int chunkZ) {
      {
         long now = System.currentTimeMillis();
         if (now - this.protectionAt >= 1000L) {
            this.protectionAt = now;
            this.protectionMillis = Math.max(1L, this.plugin.getSettings().getLong("chunk-governor.activity-protection-seconds", 30L)) * 1000L;
         }

         this.activeOperations.put(dev.firesmasher.fireoptimizer.util.ChunkUtils.worldPrefix(worldId) + ":" + chunkX + ":" + chunkZ, now + this.protectionMillis);
         if (++this.pruneCounter >= 1024) {
            this.pruneCounter = 0;
            this.activeOperations.entrySet().removeIf(entry -> entry.getValue() <= now);

            while (this.activeOperations.size() > 8192) {
               this.activeOperations.remove(this.activeOperations.keySet().iterator().next());
            }
         }
      }
   }

   public synchronized boolean safeToUnload(Chunk chunk) {
      if (chunk != null
         && this.plugin.getSettings().getBoolean("chunk-governor.safe-unloading.enabled", false)
         && !chunk.isForceLoaded()
         && chunk.getPluginChunkTickets().isEmpty()) {
         for (Player player : chunk.getWorld().getPlayers()) {
            Chunk playerChunk = player.getLocation().getChunk();
            if (playerChunk.getX() == chunk.getX() && playerChunk.getZ() == chunk.getZ()) {
               return false;
            }
         }

         Location spawn = chunk.getWorld().getSpawnLocation();
         if (spawn.getBlockX() >> 4 == chunk.getX() && spawn.getBlockZ() >> 4 == chunk.getZ()) {
            return false;
         }

         long now = System.currentTimeMillis();
         this.activeOperations.entrySet().removeIf(entry -> entry.getValue() <= now);
         return !this.activeOperations.containsKey(key(chunk));
      } else {
         return false;
      }
   }

   public int mitigateOverloadedWorlds() {
      if (!Sched.FOLIA
         && this.plugin.getSettings().getBoolean("chunk-governor.enabled", true)
         && this.plugin.getSettings().getBoolean("chunk-governor.safe-unloading.enabled", false)) {
         int maxPerPass = Math.max(1, this.plugin.getSettings().getInt("chunk-governor.safe-unloading.max-unloads-per-pass", 4));
         int unloaded = 0;

         for (World world : Bukkit.getWorlds()) {
            int limit = Math.max(
               0,
               this.plugin
                  .getSettings()
                  .getInt("chunk-governor.world-limits." + world.getName(), this.plugin.getSettings().getInt("chunk-governor.max-loaded-chunks-per-world", 0))
            );
            if (limit != 0 && world.getLoadedChunks().length > limit) {
               int loaded = world.getLoadedChunks().length;
               Chunk[] var7 = world.getLoadedChunks();
               int var8 = var7.length;
               int var9 = 0;

               while (true) {
                  if (var9 < var8) {
                     Chunk chunk = var7[var9];
                     if (loaded > limit && unloaded < maxPerPass) {
                        if (this.safeToUnload(chunk) && world.unloadChunk(chunk.getX(), chunk.getZ(), true)) {
                           unloaded++;
                           loaded--;
                           this.plugin
                              .getLogger()
                              .info(
                                 "Safely unloaded inactive chunk "
                                    + world.getName()
                                    + " "
                                    + chunk.getX()
                                    + ","
                                    + chunk.getZ()
                                    + " to enforce its configured chunk limit."
                              );
                        }

                        var9++;
                        continue;
                     }
                  }

                  if (unloaded >= maxPerPass) {
                     return unloaded;
                  }
                  break;
               }
            }
         }

         return unloaded;
      } else {
         return 0;
      }
   }

   private static String key(Chunk chunk) {
      return dev.firesmasher.fireoptimizer.util.ChunkUtils.worldPrefix(chunk.getWorld().getUID()) + ":" + chunk.getX() + ":" + chunk.getZ();
   }
}
