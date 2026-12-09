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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Boss;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.inventory.ItemStack;
import dev.firesmasher.fireoptimizer.util.Sched;

/**
 * Shrinks the number of entities in a chunk: merges dropped items and XP orbs, trims item piles,
 * and removes surplus mobs. Chunks are processed a few per tick so it never causes a lag spike.
 */
final class EntityMinimizer {
   private final FireOptimizer plugin;
   private final Deque<Chunk> queue = new ArrayDeque<>();
   private final Set<String> disabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   private final Set<EntityType> exempt = EnumSet.noneOf(EntityType.class);
   private Sched.Handle task;
   private int idleTicks;
   private int intervalTicks;
   private int chunksPerTick;
   private int minEntities;
   private boolean items;
   private boolean orbs;
   private boolean mobs;
   private boolean removePersistent;
   private int maxItems;
   private int maxMobs;
   private double itemMergeDistance;
   private double orbMergeDistance;

   EntityMinimizer(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      this.stop();
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      String base = "fireoptimizer.entity-minimizer.";
      if (!cfg.getBoolean(base + "enabled", true)) {
         return;
      }

      this.intervalTicks = Math.max(5, cfg.getInt(base + "interval-seconds", 30)) * 20;
      this.chunksPerTick = Math.max(1, cfg.getInt(base + "chunks-per-tick", 8));
      this.minEntities = Math.max(1, cfg.getInt(base + "min-entities-in-chunk", 20));
      this.items = cfg.getBoolean(base + "items.enabled", true);
      this.maxItems = Math.max(1, cfg.getInt(base + "items.max-per-chunk", 80));
      this.itemMergeDistance = Math.max(0.5D, cfg.getDouble(base + "items.merge-distance", 4.0D));
      this.orbs = cfg.getBoolean(base + "xp-orbs.enabled", true);
      this.orbMergeDistance = Math.max(0.5D, cfg.getDouble(base + "xp-orbs.merge-distance", 6.0D));
      this.mobs = cfg.getBoolean(base + "mobs.enabled", true);
      this.maxMobs = Math.max(1, cfg.getInt(base + "mobs.max-per-chunk", 80));
      this.removePersistent = cfg.getBoolean(base + "mobs.remove-persistent", false);
      this.disabledWorlds.clear();
      cfg.getStringList(base + "disabled-worlds").forEach(w -> this.disabledWorlds.add(w.toLowerCase(Locale.ROOT)));
      this.exempt.clear();
      for (String name : cfg.getStringList(base + "mobs.exempt-types")) {
         try {
            this.exempt.add(EntityType.valueOf(name.toUpperCase(Locale.ROOT)));
         } catch (IllegalArgumentException exception) {
            this.plugin.getLogger().warning("entity-minimizer: unknown entity type '" + name + "'");
         }
      }

      this.idleTicks = 0;
      this.task = Sched.timer(this.plugin, this::tick, 200L, 1L);
   }

   void stop() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }

      this.queue.clear();
   }

   private void tick() {
      if (this.queue.isEmpty()) {
         if (++this.idleTicks < this.intervalTicks) {
            return;
         }

         this.idleTicks = 0;
         for (World world : Bukkit.getWorlds()) {
            if (!world.getPlayers().isEmpty() && !this.disabledWorlds.contains(world.getName())) {
               for (Chunk chunk : world.getLoadedChunks()) {
                  this.queue.add(chunk);
               }
            }
         }
      }

      long start = System.nanoTime();
      for (int i = 0; i < this.chunksPerTick && !this.queue.isEmpty(); i++) {
         Chunk chunk = this.queue.poll();
         if (Sched.FOLIA) {
            Sched.region(this.plugin, chunk.getWorld(), chunk.getX(), chunk.getZ(), () -> {
               if (chunk.isLoaded() && chunk.isEntitiesLoaded()) {
                  this.process(chunk);
               }
            });
         } else if (chunk.isLoaded() && chunk.isEntitiesLoaded()) {
            this.process(chunk);
         }

         // Hard cap on the time spent here per tick (1.5 ms) so a heavy chunk can never spike MSPT.
         if (System.nanoTime() - start > 1_500_000L) {
            break;
         }
      }
   }

   private void process(Chunk chunk) {
      Entity[] entities = chunk.getEntities();
      if (entities.length < this.minEntities) {
         return;
      }

      List<Item> droppedItems = new ArrayList<>();
      List<ExperienceOrb> experience = new ArrayList<>();
      List<LivingEntity> living = new ArrayList<>();
      for (Entity entity : entities) {
         if (!entity.isValid()) {
            continue;
         }

         if (entity instanceof Item item) {
            if (item.customName() == null && item.getPickupDelay() < 32767) {
               droppedItems.add(item);
            }
         } else if (entity instanceof ExperienceOrb orb) {
            experience.add(orb);
         } else if (entity instanceof LivingEntity mob && this.removable(mob)) {
            living.add(mob);
         }
      }

      if (this.items) {
         this.minimizeItems(droppedItems);
      }

      if (this.orbs) {
         this.mergeOrbs(experience);
      }

      if (this.mobs) {
         this.trimMobs(living);
      }
   }

   private boolean removable(LivingEntity mob) {
      if (mob instanceof Player || mob instanceof Boss || this.exempt.contains(mob.getType()) || mob.getType() == EntityType.ARMOR_STAND) {
         return false;
      }

      if (mob.customName() != null || mob.isLeashed() || mob.getVehicle() != null || !mob.getPassengers().isEmpty()) {
         return false;
      }

      if (mob instanceof Tameable tameable && tameable.isTamed()) {
         return false;
      }

      return this.removePersistent || mob.getRemoveWhenFarAway();
   }

   private void minimizeItems(List<Item> list) {
      List<Item> remaining = new ArrayList<>();
      int limit = Math.min(list.size(), 300);
      for (int i = 0; i < limit; i++) {
         Item a = list.get(i);
         if (!a.isValid()) {
            continue;
         }

         for (int j = i + 1; j < limit; j++) {
            Item b = list.get(j);
            if (!b.isValid() || a.getLocation().distanceSquared(b.getLocation()) > this.itemMergeDistance * this.itemMergeDistance) {
               continue;
            }

            ItemStack first = a.getItemStack();
            ItemStack second = b.getItemStack();
            int total = first.getAmount() + second.getAmount();
            if (first.isSimilar(second) && total <= first.getMaxStackSize()) {
               first.setAmount(total);
               a.setItemStack(first);
               b.remove();
            }
         }
      }

      for (Item item : list) {
         if (item.isValid()) {
            remaining.add(item);
         }
      }

      if (remaining.size() > this.maxItems) {
         remaining.sort(Comparator.comparingInt(Item::getTicksLived).reversed());
         for (int i = 0; i < remaining.size() - this.maxItems; i++) {
            remaining.get(i).remove();
         }
      }
   }

   private void mergeOrbs(List<ExperienceOrb> list) {
      int limit = Math.min(list.size(), 300);
      for (int i = 0; i < limit; i++) {
         ExperienceOrb a = list.get(i);
         if (!a.isValid()) {
            continue;
         }

         for (int j = i + 1; j < limit; j++) {
            ExperienceOrb b = list.get(j);
            if (b.isValid() && a.getLocation().distanceSquared(b.getLocation()) <= this.orbMergeDistance * this.orbMergeDistance) {
               a.setExperience(a.getExperience() + b.getExperience());
               b.remove();
            }
         }
      }
   }

   private void trimMobs(List<LivingEntity> list) {
      int excess = list.size() - this.maxMobs;
      if (excess <= 0) {
         return;
      }

      Map<EntityType, List<LivingEntity>> groups = new EnumMap<>(EntityType.class);
      for (LivingEntity mob : list) {
         groups.computeIfAbsent(mob.getType(), type -> new ArrayList<>()).add(mob);
      }

      for (List<LivingEntity> group : groups.values()) {
         group.sort(Comparator.comparingInt(LivingEntity::getTicksLived));
      }

      while (excess-- > 0) {
         List<LivingEntity> largest = null;
         for (List<LivingEntity> group : groups.values()) {
            if (largest == null || group.size() > largest.size()) {
               largest = group;
            }
         }

         if (largest == null || largest.isEmpty()) {
            return;
         }

         largest.removeLast().remove();
      }
   }
}
