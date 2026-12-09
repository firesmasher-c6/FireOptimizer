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
import dev.firesmasher.fireoptimizer.model.OptimizationLevel;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesUnloadEvent;
import dev.firesmasher.fireoptimizer.util.Sched;

/**
 * Two opt-in server tuners, both off by default and both fully reversible:
 * <ul>
 *   <li><b>Mob AI culling</b>: mobs with no player within {@code active-radius} stop thinking ({@link Mob#setAware}); they wake
 *       up again when a player comes near, when the feature is switched off, and before their chunk unloads.</li>
 *   <li><b>Dynamic simulation distance</b>: while the adaptive optimizer is at or above {@code trigger-level}, each world's
 *       simulation distance is lowered to {@code simulation-distance}; the original value is restored afterwards.</li>
 * </ul>
 */
final class ServerTuner implements Listener {
   private final FireOptimizer plugin;
   private Sched.Handle task;

   private boolean aiEnabled;
   private double radiusSquared;
   private boolean aiOnlyUnderLoad;
   private final Set<String> aiDisabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
   private final Set<EntityType> aiExempt = EnumSet.noneOf(EntityType.class);

   private boolean distanceEnabled;
   private OptimizationLevel triggerLevel = OptimizationLevel.ELEVATED;
   private int targetSimulation;
   private final Set<String> distanceDisabledWorlds = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

   /** Mobs this tuner put to sleep, so only those are ever woken. */
   private final Set<UUID> sleeping = new HashSet<>();
   /** World id -> simulation distance before this tuner lowered it. */
   private final Map<UUID, Integer> originalSimulation = new HashMap<>();

   ServerTuner(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void reload() {
      this.stopTask();
      this.restoreAll();
      FileConfiguration cfg = this.plugin.getConfiguration("config.yml");
      this.aiEnabled = cfg.getBoolean("fireoptimizer.mob-ai-culling.enabled", false);
      double radius = Math.max(8, cfg.getInt("fireoptimizer.mob-ai-culling.active-radius", 48));
      this.radiusSquared = radius * radius;
      this.aiOnlyUnderLoad = cfg.getBoolean("fireoptimizer.mob-ai-culling.only-under-load", true);
      this.aiDisabledWorlds.clear();
      cfg.getStringList("fireoptimizer.mob-ai-culling.disabled-worlds").forEach(world -> this.aiDisabledWorlds.add(world.toLowerCase(Locale.ROOT)));
      this.aiExempt.clear();

      for (String name : cfg.getStringList("fireoptimizer.mob-ai-culling.exempt-types")) {
         try {
            this.aiExempt.add(EntityType.valueOf(name.toUpperCase(Locale.ROOT)));
         } catch (IllegalArgumentException ignored) {
            this.plugin.getLogger().warning("mob-ai-culling: unknown entity type '" + name + "'");
         }
      }

      this.distanceEnabled = cfg.getBoolean("fireoptimizer.dynamic-distance.enabled", false);
      this.targetSimulation = Math.max(2, Math.min(32, cfg.getInt("fireoptimizer.dynamic-distance.simulation-distance", 6)));
      this.triggerLevel = "CRITICAL".equalsIgnoreCase(cfg.getString("fireoptimizer.dynamic-distance.trigger-level", "ELEVATED"))
         ? OptimizationLevel.CRITICAL
         : OptimizationLevel.ELEVATED;
      this.distanceDisabledWorlds.clear();
      cfg.getStringList("fireoptimizer.dynamic-distance.disabled-worlds").forEach(world -> this.distanceDisabledWorlds.add(world.toLowerCase(Locale.ROOT)));

      if (this.aiEnabled || this.distanceEnabled) {
         long period = Math.max(20L, cfg.getLong("fireoptimizer.mob-ai-culling.check-interval-seconds", 5L) * 20L);
         this.task = Sched.timer(this.plugin, this::tick, 100L, period);
      }
   }

   void stop() {
      this.stopTask();
      this.restoreAll();
   }

   int sleepingMobs() {
      return this.sleeping.size();
   }

   boolean distanceReduced() {
      return !this.originalSimulation.isEmpty();
   }

   private void stopTask() {
      if (this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }

   private void tick() {
      if (Sched.FOLIA) {
         return;
      }

      OptimizationLevel level = this.plugin.getAutoOptimizationManager().level();
      if (this.distanceEnabled) {
         this.tuneDistance(level);
      }

      if (this.aiEnabled) {
         if (this.aiOnlyUnderLoad && level == OptimizationLevel.NORMAL) {
            this.wakeAll();
         } else {
            this.cullMobs();
         }
      }
   }

   private void tuneDistance(OptimizationLevel level) {
      boolean reduce = level != OptimizationLevel.NORMAL && level.ordinal() >= this.triggerLevel.ordinal();

      for (World world : Bukkit.getWorlds()) {
         if (this.distanceDisabledWorlds.contains(world.getName())) {
            continue;
         }

         UUID id = world.getUID();
         if (reduce) {
            int current = world.getSimulationDistance();
            this.originalSimulation.putIfAbsent(id, current);
            int target = Math.min(this.targetSimulation, this.originalSimulation.get(id));
            if (current != target) {
               world.setSimulationDistance(target);
            }
         } else {
            Integer original = this.originalSimulation.remove(id);
            if (original != null) {
               world.setSimulationDistance(original);
            }
         }
      }
   }

   private void cullMobs() {
      Set<UUID> seen = new HashSet<>();

      for (World world : Bukkit.getWorlds()) {
         if (this.aiDisabledWorlds.contains(world.getName())) {
            continue;
         }

         List<Player> players = world.getPlayers();
         double[] px = new double[players.size()];
         double[] py = new double[players.size()];
         double[] pz = new double[players.size()];

         for (int i = 0; i < px.length; i++) {
            Player player = players.get(i);
            px[i] = player.getX();
            py[i] = player.getY();
            pz[i] = player.getZ();
         }

         for (Mob mob : world.getEntitiesByClass(Mob.class)) {
            if (this.exempt(mob)) {
               continue;
            }

            UUID id = mob.getUniqueId();
            seen.add(id);
            boolean near = false;

            for (int i = 0; i < px.length && !near; i++) {
               double dx = mob.getX() - px[i];
               double dy = mob.getY() - py[i];
               double dz = mob.getZ() - pz[i];
               near = dx * dx + dy * dy + dz * dz <= this.radiusSquared;
            }

            if (near) {
               if (this.sleeping.remove(id)) {
                  mob.setAware(true);
               }
            } else if (mob.isAware()) {
               mob.setAware(false);
               this.sleeping.add(id);
            }
         }
      }

      // Forget mobs that died or despawned while asleep.
      this.sleeping.retainAll(seen);
   }

   private boolean exempt(Mob mob) {
      return this.aiExempt.contains(mob.getType())
         || mob.customName() != null
         || mob.isLeashed()
         || mob.isInsideVehicle()
         || !mob.getPassengers().isEmpty()
         || mob instanceof Tameable tameable && tameable.isTamed();
   }

   private void wakeAll() {
      for (UUID id : new ArrayList<>(this.sleeping)) {
         Entity entity = Bukkit.getEntity(id);
         if (entity instanceof Mob mob) {
            mob.setAware(true);
         }
      }

      this.sleeping.clear();
   }

   private void restoreAll() {
      this.wakeAll();

      for (Map.Entry<UUID, Integer> entry : new ArrayList<>(this.originalSimulation.entrySet())) {
         World world = Bukkit.getWorld(entry.getKey());
         if (world != null) {
            world.setSimulationDistance(entry.getValue());
         }
      }

      this.originalSimulation.clear();
   }

   /** A sleeping mob is saved with its AI switched off, so wake it before its chunk's entities are written to disk. */
   @EventHandler
   public void onEntitiesUnload(EntitiesUnloadEvent event) {
      if (this.sleeping.isEmpty()) {
         return;
      }

      for (Entity entity : event.getEntities()) {
         if (entity instanceof Mob mob && this.sleeping.remove(mob.getUniqueId())) {
            mob.setAware(true);
         }
      }
   }
}
