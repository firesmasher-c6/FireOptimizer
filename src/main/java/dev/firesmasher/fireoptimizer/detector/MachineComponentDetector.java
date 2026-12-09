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

package dev.firesmasher.fireoptimizer.detector;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.analysis.ConnectedComponentAnalyzer;
import java.util.List;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;

public final class MachineComponentDetector {
   private final FireOptimizer plugin;
   private final ConnectedComponentAnalyzer componentAnalyzer;
   private final RedstoneClockDetector redstoneClockDetector = new RedstoneClockDetector();
   private final HopperClockDetector hopperClockDetector = new HopperClockDetector();
   private final PistonMachineDetector pistonMachineDetector = new PistonMachineDetector();

   public MachineComponentDetector(FireOptimizer plugin, ConnectedComponentAnalyzer componentAnalyzer) {
      this.plugin = plugin;
      this.componentAnalyzer = componentAnalyzer;
   }

   public MachineComponentDetector.MachineAnalysis analyze(Location location, String activityType) {
      int radius = this.plugin.getSettings().getInt("freeze.analysis-radius", 4);
      int maximum = this.plugin.getSettings().getInt("freeze.max-analysis-blocks", 512);
      List<Block> blocks = this.componentAnalyzer.analyze(location, radius, maximum);
      if (blocks.isEmpty()) {
         return new MachineComponentDetector.MachineAnalysis("UNCONFIRMED_ACTIVITY", List.of(), 0);
      }

      String type = this.classify(blocks, activityType);
      if (type.equals("UNCONFIRMED_ACTIVITY")) {
         return new MachineComponentDetector.MachineAnalysis(type, blocks, 0);
      }

      int harmful = (int)blocks.stream().filter(block -> isHarmfulForType(block.getType(), type)).count();
      return new MachineComponentDetector.MachineAnalysis(type, blocks, harmful);
   }

   String classify(List<Block> blocks, String activityType) {
      long observers = count(blocks, Material.OBSERVER);
      if (observers >= 2L
         && ("observer-activity".equals(activityType) || "piston-activity".equals(activityType) || "redstone-clock".equals(activityType))
         && RedstoneClockDetector.hasPhysicalLoop(blocks)) {
         return "OBSERVER_SPAM";
      } else if (this.hopperClockDetector.detects(blocks) && "hopper-clock".equals(activityType)) {
         return "HOPPER_CLOCK";
      } else if ("dispenser-activity".equals(activityType) && count(blocks, Material.DISPENSER) >= 2L) {
         return "DISPENSER_SPAM";
      } else if ("dropper-activity".equals(activityType) && count(blocks, Material.DROPPER) >= 2L) {
         return "DROPPER_SPAM";
      } else if ("entity-activity".equals(activityType) && count(blocks, Material.SPAWNER) > 0L) {
         return "SPAWNER_FARM";
      } else if ("tnt-activity".equals(activityType) && count(blocks, Material.DISPENSER) + count(blocks, Material.TNT) >= 1L) {
         return "TNT_SPAM";
      } else if ("falling-block-activity".equals(activityType)
         && count(blocks, Material.PISTON) + count(blocks, Material.STICKY_PISTON) + count(blocks, Material.OBSERVER) + count(blocks, Material.TNT) >= 1L) {
         return "GRAVITY_MACHINE";
      } else if ("fluid-activity".equals(activityType)
         && count(blocks, Material.DISPENSER) + count(blocks, Material.PISTON) + count(blocks, Material.STICKY_PISTON) + count(blocks, Material.OBSERVER) >= 1L) {
         return "FLUID_MACHINE";
      } else if ("death-activity".equals(activityType) && count(blocks, Material.HOPPER) >= 1L) {
         return "MOB_GRINDER";
      } else if ("crafter-activity".equals(activityType) && count(blocks, Material.CRAFTER) >= 2L) {
         return "CRAFTER_SPAM";
      } else if (this.pistonMachineDetector.detects(blocks, activityType)) {
         return "PISTON_SPAM";
      } else {
         return this.redstoneClockDetector.detects(blocks) ? "REDSTONE_CLOCK" : "UNCONFIRMED_ACTIVITY";
      }
   }

   private static long count(List<Block> blocks, Material material) {
      return blocks.stream().filter(block -> block.getType() == material).count();
   }

   private static boolean isHarmfulForType(Material material, String type) {
      return switch (type) {
         case "HOPPER_CLOCK" -> material == Material.HOPPER
            || material == Material.REDSTONE_WIRE
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH;
         case "DISPENSER_SPAM" -> material == Material.DISPENSER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH;
         case "DROPPER_SPAM" -> material == Material.DROPPER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH;
         case "SPAWNER_FARM" -> material == Material.SPAWNER
            || material == Material.HOPPER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH;
         case "TNT_SPAM" -> material == Material.TNT
            || material == Material.DISPENSER
            || material == Material.OBSERVER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH
            || material == Material.REDSTONE_BLOCK
            || material == Material.LEVER
            || material.name().endsWith("_BUTTON")
            || material.name().endsWith("_PRESSURE_PLATE");
         case "GRAVITY_MACHINE" -> material == Material.PISTON
            || material == Material.STICKY_PISTON
            || material == Material.OBSERVER
            || material == Material.TNT
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_BLOCK
            || material == Material.LEVER
            || material.name().endsWith("_BUTTON")
            || material.name().endsWith("_PRESSURE_PLATE");
         case "FLUID_MACHINE" -> material == Material.DISPENSER
            || material == Material.PISTON
            || material == Material.STICKY_PISTON
            || material == Material.OBSERVER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_BLOCK
            || material == Material.LEVER;
         case "MOB_GRINDER" -> material == Material.HOPPER
            || material == Material.DROPPER
            || material == Material.DISPENSER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR;
         case "CRAFTER_SPAM" -> material == Material.CRAFTER
            || material == Material.HOPPER
            || material == Material.DROPPER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH;
         case "PISTON_SPAM" -> material == Material.PISTON
            || material == Material.STICKY_PISTON
            || material == Material.OBSERVER
            || material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_BLOCK
            || material == Material.LEVER
            || material.name().endsWith("_BUTTON")
            || material.name().endsWith("_PRESSURE_PLATE");
         case "OBSERVER_SPAM" -> material == Material.OBSERVER
            || material == Material.PISTON
            || material == Material.STICKY_PISTON
            || material == Material.REDSTONE_WIRE
            || material == Material.REDSTONE_BLOCK
            || material == Material.LEVER
            || material.name().endsWith("_BUTTON")
            || material.name().endsWith("_PRESSURE_PLATE");
         case "REDSTONE_CLOCK" -> material == Material.REDSTONE_WIRE
            || material == Material.REPEATER
            || material == Material.COMPARATOR
            || material == Material.REDSTONE_TORCH
            || material == Material.REDSTONE_WALL_TORCH
            || material == Material.OBSERVER
            || material == Material.REDSTONE_BLOCK
            || material == Material.LEVER
            || material.name().endsWith("_BUTTON")
            || material.name().endsWith("_PRESSURE_PLATE");
         default -> false;
      };
   }

   public record MachineAnalysis(String type, List<Block> components, int harmfulBlockCount) {
      public MachineAnalysis {
         components = List.copyOf(components);
      }

      public boolean confirmed() {
         return !this.type.equals("UNCONFIRMED_ACTIVITY") && this.harmfulBlockCount > 0;
      }
   }
}
