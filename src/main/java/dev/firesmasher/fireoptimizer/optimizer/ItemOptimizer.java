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

package dev.firesmasher.fireoptimizer.optimizer;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import dev.firesmasher.fireoptimizer.util.Sched;

public final class ItemOptimizer {
   private final FireOptimizer plugin;
   private final ArrayDeque<ItemOptimizer.ChunkRef> queue = new ArrayDeque<>();
   private Sched.Handle task;
   private long nextAllowedRun;

   public ItemOptimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public boolean requestCleanup(boolean manual) {
      if (!Bukkit.isPrimaryThread()) {
         throw new IllegalStateException("Item cleanup must be requested on the server thread.");
      }

      FileConfiguration config = this.plugin.getConfiguration("optimization.yml");
      if (config.getBoolean("item-cleanup.enabled", false) && this.task == null) {
         long now = System.currentTimeMillis();
         if (!manual && now < this.nextAllowedRun) {
            return false;
         }

         Set<Material> allowed = this.allowlist(config.getStringList("item-cleanup.removable-materials"));
         if (allowed.isEmpty()) {
            this.plugin.getLogger().warning("Item cleanup is enabled but the material allowlist has no valid entries.");
            return false;
         }

         int maxChunks = Math.max(1, config.getInt("item-cleanup.max-chunks-per-run", 64));

         label45:
         for (World world : Bukkit.getWorlds()) {
            Chunk[] removalsLimit = Sched.loadedChunks(world);
            int entitiesLimit = removalsLimit.length;
            int chunksPerTick = 0;

            while (true) {
               if (chunksPerTick < entitiesLimit) {
                  Chunk chunk = removalsLimit[chunksPerTick];
                  if (this.queue.size() != maxChunks) {
                     this.queue.addLast(new ItemOptimizer.ChunkRef(world.getUID(), chunk.getX(), chunk.getZ()));
                     chunksPerTick++;
                     continue;
                  }
               }

               if (this.queue.size() == maxChunks) {
                  break label45;
               }
               break;
            }
         }

         if (this.queue.isEmpty()) {
            return false;
         }

         this.nextAllowedRun = now + Math.max(1, config.getInt("item-cleanup.cooldown-seconds", 300)) * 1000L;
         long minAge = Math.max(1L, config.getLong("item-cleanup.minimum-age-seconds", 300L)) * 20L;
         int removalsLimit = Math.max(1, config.getInt("item-cleanup.max-removals-per-run", 100));
         int entitiesLimit = Math.max(1, config.getInt("item-cleanup.max-entities-per-chunk", 512));
         int chunksPerTick = Math.max(1, config.getInt("item-cleanup.chunks-per-tick", 1));
         java.util.concurrent.atomic.AtomicInteger removed = new java.util.concurrent.atomic.AtomicInteger();
         this.plugin.getLogger().info("Safe item cleanup scanning at most " + this.queue.size() + " loaded chunks.");
         this.task = Sched.timer(this.plugin,
               () -> {
                  int scanned = 0;

                  while (scanned++ < chunksPerTick && !this.queue.isEmpty() && removed.get() < removalsLimit) {
                     ItemOptimizer.ChunkRef ref = this.queue.pollFirst();
                     World worldx = Bukkit.getWorld(ref.worldId());
                     if (worldx == null) {
                        continue;
                     }

                     Sched.region(this.plugin, worldx, ref.x(), ref.z(), () -> {
                        if (!worldx.isChunkLoaded(ref.x(), ref.z())) {
                           return;
                        }

                        Entity[] entities = worldx.getChunkAt(ref.x(), ref.z()).getEntities();
                        int count = Math.min(entities.length, entitiesLimit);

                        for (int i = 0; i < count && removed.get() < removalsLimit; i++) {
                           if (entities[i] instanceof Item item
                              && item.isValid()
                              && item.isOnGround()
                              && item.getTicksLived() >= minAge
                              && item.getOwner() == null
                              && item.getThrower() == null
                              && !this.plugin.getEntityGovernor().isProtected(item)) {
                              ItemStack stack = item.getItemStack();
                              if (allowed.contains(stack.getType()) && !stack.hasItemMeta()) {
                                 item.remove();
                                 removed.incrementAndGet();
                              }
                           }
                        }
                     });
                  }

                  if (this.queue.isEmpty() || removed.get() >= removalsLimit) {
                     this.finish(removed.get());
                  }
               },
               1L,
               1L
            );
         return true;
      } else {
         return false;
      }
   }

   private Set<Material> allowlist(List<String> strings) {
      Set<Material> result = new HashSet<>();

      for (String value : strings) {
         Material material = Material.matchMaterial(value);
         if (material != null && material.isItem()) {
            result.add(material);
         } else {
            this.plugin.getLogger().warning("Ignoring invalid item cleanup material: " + value);
         }
      }

      return result;
   }

   private void finish(int count) {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.queue.clear();
      this.plugin.getLogger().info("Safe item cleanup complete; " + count + " eligible items removed.");
   }

   public void shutdown() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.queue.clear();
   }

   private record ChunkRef(UUID worldId, int x, int z) {
   }
}
