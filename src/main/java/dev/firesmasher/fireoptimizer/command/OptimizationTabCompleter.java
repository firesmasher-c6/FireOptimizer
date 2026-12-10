/*
 * ============================================================================
 *  GNU General Public License v3 (GPLv3)
 * ============================================================================
 *
 *  FireOptimizer  - FireSmasher (firesmasher-c6)
 *  KZOPTIMIZER    - Kaizen (arthurcpvp-tech)
 *  Full version  : 1.1.0+1.1.3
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

package dev.firesmasher.fireoptimizer.command;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.manager.WarningManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public final class OptimizationTabCompleter implements TabCompleter {
   private final FireOptimizer plugin;

   public OptimizationTabCompleter(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      boolean hasPermission = sender.hasPermission("fireoptimizer.admin")
         || OptimizationCommand.helpCommands()
            .stream()
            .map(value -> OptimizationCommand.permissionFor(this.plugin, value))
            .filter(value -> !value.isEmpty())
            .anyMatch(sender::hasPermission);
      boolean completingHelp = args.length == 1 && "help".startsWith(args[0].toLowerCase(Locale.ROOT));
      if (!hasPermission && !completingHelp) {
         return List.of();
      }

      if (args.length > 1) {
         String permission = OptimizationCommand.permissionFor(this.plugin, args[0]);
         if (!permission.isEmpty() && !sender.hasPermission("fireoptimizer.admin") && !sender.hasPermission(permission)) {
            return List.of();
         }
      }

      if (args.length == 1) {
         String prefix = args[0].toLowerCase(Locale.ROOT);
         return OptimizationCommand.helpCommands().stream().filter(value -> value.startsWith(prefix)).filter(value -> {
            String permission = OptimizationCommand.permissionFor(this.plugin, value);
            return permission.isEmpty() || sender.hasPermission("fireoptimizer.admin") || sender.hasPermission(permission);
         }).toList();
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("web")) {
         return filter(List.of("grant", "revoke", "list", "logout"), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("warnings")) {
         return filter(List.of("list", "check", "reset", "set", "add", "remove"), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("freeze")) {
         return filter(this.plugin.getLagDetectionManager().recentConfirmed().stream().map(machine -> machine.id()).toList(), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("inspect")) {
         List<String> ids = new ArrayList<>(
            this.plugin.getLagDetectionManager().recentConfirmed().stream().map(machine -> machine.id()).toList()
         );
         this.plugin.getFreezeManager().list().stream().map(machine -> machine.id()).forEach(ids::add);
         return filter(ids.stream().distinct().toList(), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("tp")) {
         List<String> ids = new ArrayList<>(this.plugin.getFreezeManager().list().stream().map(machine -> machine.id()).toList());
         this.plugin.getLagDetectionManager().recentConfirmed().stream().map(machine -> machine.id()).forEach(ids::add);
         return filter(ids.stream().distinct().toList(), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("unfreeze")) {
         return filter(this.plugin.getFreezeManager().list().stream().map(machine -> machine.id()).toList(), args[1]);
      }

      if (args.length == 2 && args[0].equalsIgnoreCase("override")) {
         return filter(this.plugin.getLagDetectionManager().recentConfirmed().stream().map(machine -> machine.id()).toList(), args[1]);
      }

      if (args.length == 3 && args[0].equalsIgnoreCase("redstone") && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
         return filter(this.plugin.getServer().getWorlds().stream().map(world -> world.getName()).toList(), args[2]);
      }

      if (args.length == 3 && args[0].equalsIgnoreCase("warnings")) {
         return filter(this.plugin.getWarningManager().records().stream().map(WarningManager.PlayerRecord::name).toList(), args[2]);
      }

      if (args.length == 4 && args[0].equalsIgnoreCase("warnings")) {
         int maximum = this.plugin.getWarningManager().maximum();
         return IntStream.of(0, 1, 5, maximum)
            .map(value -> Math.min(value, maximum))
            .distinct()
            .mapToObj(Integer::toString)
            .filter(value -> value.startsWith(args[3]))
            .toList();
      }

      if (args.length == 2
         && (
            args[0].equalsIgnoreCase("auto")
               || args[0].equalsIgnoreCase("redstone")
               || args[0].equalsIgnoreCase("profile")
               || args[0].equalsIgnoreCase("protection")
         )) {
         String prefix = args[1].toLowerCase(Locale.ROOT);

         List<String> options = switch (args[0].toLowerCase(Locale.ROOT)) {
            case "redstone" -> List.of("status", "on", "off");
            case "profile" -> List.of("balanced", "performance", "extreme", "custom");
            case "protection" -> List.of("on", "off", "status");
            default -> List.of("on", "off");
         };
         return options.stream().filter(value -> value.startsWith(prefix)).toList();
      } else {
         return List.of();
      }
   }

   private static List<String> filter(List<String> values, String prefix) {
      String normalized = prefix.toLowerCase(Locale.ROOT);
      return values.stream().filter(value -> value.toLowerCase(Locale.ROOT).startsWith(normalized)).toList();
   }
}
