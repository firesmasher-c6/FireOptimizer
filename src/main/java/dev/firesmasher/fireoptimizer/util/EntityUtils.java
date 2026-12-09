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

package dev.firesmasher.fireoptimizer.util;

import java.util.List;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;

public final class EntityUtils {
   private EntityUtils() {
   }

   public static EntityUtils.Counts count(World world) {
      int items = 0;
      int mobs = 0;
      int villagers = 0;
      int projectiles = 0;
      int living = 0;
      if (Sched.FOLIA) {
         int total = 0;
         try {
            total = world.getEntityCount();
         } catch (Throwable ignored) {
         }

         return new EntityUtils.Counts(total, 0, 0, 0, 0, 0);
      }

      List<Entity> entities = world.getEntities();

      for (Entity entity : entities) {
         if (entity instanceof Item) {
            items++;
         } else if (entity instanceof Villager) {
            villagers++;
            living++;
         } else if (entity instanceof Projectile) {
            projectiles++;
         } else if (entity instanceof LivingEntity) {
            mobs++;
            living++;
         }
      }

      return new EntityUtils.Counts(entities.size(), living, items, mobs, villagers, projectiles);
   }

   public record Counts(int total, int living, int items, int mobs, int villagers, int projectiles) {
   }
}
