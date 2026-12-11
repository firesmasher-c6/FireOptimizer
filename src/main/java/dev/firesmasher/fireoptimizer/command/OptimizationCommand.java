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

package dev.firesmasher.fireoptimizer.command;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.analysis.ServerLoadAnalyzer;
import dev.firesmasher.fireoptimizer.detector.LagMachineDetector;
import dev.firesmasher.fireoptimizer.freeze.FreezeManager;
import dev.firesmasher.fireoptimizer.gui.DialogKit;
import dev.firesmasher.fireoptimizer.gui.MachineDialogs;
import dev.firesmasher.fireoptimizer.manager.RedstoneManager;
import dev.firesmasher.fireoptimizer.manager.WarningManager;
import dev.firesmasher.fireoptimizer.model.FrozenMachine;
import dev.firesmasher.fireoptimizer.model.OptimizationProfile;
import dev.firesmasher.fireoptimizer.model.OptimizationResult;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.profiler.PerformanceProfiler;
import dev.firesmasher.fireoptimizer.util.MemoryUtils;
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public final class OptimizationCommand implements CommandExecutor {
   private static final List<String> HELP_COMMANDS = List.of(
      "help",
      "gui",
      "reload",
      "status",
      "optimize",
      "performance",
      "lag",
      "scan",
      "inspect",
      "freeze",
      "unfreeze",
      "freezeall",
      "unfreezeall",
      "tp",
      "override",
      "chunks",
      "entities",
      "memory",
      "redstone",
      "auto",
      "profile",
      "diagnose",
      "profiler",
      "history",
      "protection",
      "topchunks",
      "bar",
      "case",
      "web",
      "warnings",
      "version"
   );
   private final FireOptimizer plugin;
   private final VersionCommand version;

   public OptimizationCommand(FireOptimizer plugin) {
      this.plugin = plugin;
      this.version = new VersionCommand(plugin);
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      String permission = this.requiredPermission(args);
      boolean helpCommand = args.length > 0 && args[0].equalsIgnoreCase("help");
      if (!helpCommand && !sender.hasPermission("fireoptimizer.admin") && !sender.hasPermission(permission)) {
         this.sendLocalized(sender, "permission.denied", Map.of());
         return true;
      }

      if (args.length == 0) {
         if (sender instanceof Player player && this.plugin.getGuiManager() != null) {
            this.plugin.getGuiManager().open(player);
         } else {
            this.help(sender, label);
         }

         return true;
      } else {
         try {
            switch (args[0].toLowerCase(Locale.ROOT)) {
               case "help":
                  this.help(sender, label);
                  break;
               case "gui":
                  this.gui(sender);
                  break;
               case "reload":
                  this.reload(sender);
                  break;
               case "status":
                  this.status(sender);
                  break;
               case "optimize":
                  this.optimize(sender);
                  break;
               case "performance":
                  this.performance(sender);
                  break;
               case "lag":
                  this.lag(sender);
                  break;
               case "scan":
                  this.scan(sender);
                  break;
               case "inspect":
                  this.inspect(sender, args);
                  break;
               case "freeze":
                  this.freeze(sender, args);
                  break;
               case "unfreeze":
                  this.unfreeze(sender, args);
                  break;
               case "freezeall":
                  this.freezeAll(sender);
                  break;
               case "unfreezeall":
                  this.sendLocalized(sender, "commands.unfreezeall-complete", Map.of("count", this.plugin.getFreezeManager().unfreezeAll()));
                  break;
               case "tp":
                  this.teleport(sender, args);
                  break;
               case "override":
                  this.override(sender, args);
                  break;
               case "chunks":
                  this.chunks(sender);
                  break;
               case "entities":
                  this.entities(sender);
                  break;
               case "memory":
                  this.memory(sender);
                  break;
               case "redstone":
                  this.redstone(sender, args);
                  break;
               case "auto":
                  this.auto(sender, args);
                  break;
               case "profile":
                  this.profile(sender, args);
                  break;
               case "diagnose":
                  this.diagnose(sender);
                  break;
               case "profiler":
                  this.profiler(sender);
                  break;
               case "history":
                  this.history(sender);
                  break;
               case "protection":
                  this.protection(sender, args);
                  break;
               case "warnings":
                  this.warnings(sender, args);
                  break;
               case "topchunks":
                  this.plugin.getFeatures().topChunks(sender, args);
                  break;
               case "case":
                  this.plugin.getCaseRecorder().command(sender, args);
                  break;
               case "web":
                  if (this.plugin.getWebSessions() == null) {
                     sender.sendMessage("The web viewer needs Paper/Folia 1.21.6 or newer.");
                  } else {
                     this.plugin.getWebSessions().command(sender, args);
                  }
                  break;
               case "bar":
                  this.plugin.getFeatures().toggleBar(sender);
                  break;
               case "version":
               case "ver":
                  this.version.run(sender);
                  break;
               default:
                  this.sendLocalized(sender, "error.unknown-command", Map.of("label", label));
            }
         } catch (IllegalStateException exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Command failed: " + args[0], exception);
            this.sendLocalized(sender, "error.command-failed", Map.of());
         } catch (IllegalArgumentException exception) {
            this.sendLocalized(
               sender, "error.invalid-command", Map.of("reason", exception.getMessage() == null ? "Invalid command arguments." : exception.getMessage())
            );
         }

         return true;
      }
   }

   private String requiredPermission(String[] args) {
      return args.length != 0 && !args[0].equalsIgnoreCase("gui")
         ? permissionFor(this.plugin, args[0])
         : this.plugin.getConfiguration("config.yml").getString("gui.permission", "fireoptimizer.gui");
   }

   static List<String> helpCommands() {
      return HELP_COMMANDS;
   }

   static String permissionFor(FireOptimizer plugin, String command) {
      return switch (command.toLowerCase(Locale.ROOT)) {
         case "help" -> "";
         case "gui" -> plugin.getConfiguration("config.yml").getString("gui.permission", "fireoptimizer.gui");
         case "optimize" -> "fireoptimizer.optimize";
         case "redstone" -> "fireoptimizer.redstone";
         case "auto" -> "fireoptimizer.optimize";
         case "profile" -> "fireoptimizer.optimize";
         case "protection" -> "fireoptimizer.protection";
         case "warnings" -> "fireoptimizer.warnings";
         case "web" -> "fireoptimizer.web";
         case "case" -> "fireoptimizer.case";
         default -> "fireoptimizer.admin";
      };
   }

   private void help(CommandSender sender, String label) {
      this.sendLocalized(sender, "help.title", Map.of());

      for (String command : HELP_COMMANDS) {
         String permission = permissionFor(this.plugin, command);
         if (permission.isEmpty() || sender.hasPermission("fireoptimizer.admin") || sender.hasPermission(permission)) {
            sender.sendMessage(
               this.plugin
                  .getMessageManager()
                  .component(
                     "help.command",
                     Map.of(
                        "label", label, "command", command, "description", this.plugin.getMessageManager().component("help.descriptions." + command, Map.of())
                     )
                  )
            );
         }
      }
   }

   private void gui(CommandSender sender) {
      if (this.plugin.getGuiManager() == null) {
         sender.sendMessage("The dialog menu needs Paper/Folia 1.21.6 or newer; use the text commands (/fo help).");
      } else if (sender instanceof Player player) {
         this.plugin.getGuiManager().open(player);
      } else {
         this.sendLocalized(sender, "error.player-only", Map.of());
      }
   }

   private void reload(CommandSender sender) {
      this.plugin.reloadPlugin();
      this.sendLocalized(sender, "reload.success", Map.of());
   }

   private void status(CommandSender sender) {
      PerformanceData data = this.plugin.getPerformanceManager().latest();
      if (data == null) {
         this.sendLocalized(sender, "status.waiting", Map.of());
      } else {
         if ("CRITICAL".equalsIgnoreCase(this.plugin.getServerLoadAnalyzer().analyze(data).severity())) {
            this.sendLocalized(sender, "status.critical-title", Map.of());
         }

         this.sendLocalized(
            sender,
            "status.overview",
            Map.of(
               "auto",
               this.plugin.getAutoOptimizationManager().enabled() ? "ON" : "OFF",
               "profile",
               this.plugin.getAutoOptimizationManager().profile(),
               "level",
               this.plugin.getAutoOptimizationManager().level(),
               "tps",
               PerformanceUtils.format(data.tps1m()),
               "mspt",
               PerformanceUtils.format(data.mspt())
            )
         );
         this.sendLocalized(
            sender,
            "status.details",
            Map.of(
               "protection",
               this.plugin.getProtectionManager().level(),
               "frozen",
               this.plugin.getFreezeManager().activeCount(),
               "memory",
               this.plugin.getMemoryManager().underPressure() ? "HIGH" : "NORMAL"
            )
         );
      }
   }

   private void optimize(CommandSender sender) {
      OptimizationResult result = this.plugin.getOptimizationManager().optimizeNow();
      result.actions().forEach(action -> this.send(sender, "<green>" + action + "</green>"));
   }

   private void performance(CommandSender sender) {
      PerformanceData data = this.plugin.getPerformanceManager().latest();
      if (data == null) {
         this.status(sender);
      } else {
         List<PerformanceData> history = this.plugin.getPerformanceManager().history().snapshot();
         double lowTps = history.stream().mapToDouble(PerformanceData::tps1m).min().orElse(data.tps1m());
         double peakMspt = history.stream().mapToDouble(PerformanceData::mspt).max().orElse(data.mspt());
         String cpu = data.cpuPercent() < 0.0 ? "unavailable" : PerformanceUtils.format(data.cpuPercent()) + "%";
         this.send(
            sender,
            "<aqua>TPS 1m/5m: <white>"
               + PerformanceUtils.format(data.tps1m())
               + "/"
               + PerformanceUtils.format(data.tps5m())
               + "</white> | MSPT: <white>"
               + PerformanceUtils.format(data.mspt())
               + "</white> | CPU: <white>"
               + cpu
               + "</white></aqua>"
         );
         this.send(
            sender,
            "<gray>"
               + history.size()
               + " samples; minimum TPS "
               + PerformanceUtils.format(lowTps)
               + ", peak MSPT "
               + PerformanceUtils.format(peakMspt)
               + ".</gray>"
         );
      }
   }

   private void lag(CommandSender sender) {
      List<LagMachineDetector.ConfirmedMachine> machines = this.plugin.getLagDetectionManager().recentConfirmed();
      if (machines.isEmpty()) {
         this.sendLocalized(sender, "commands.no-lag-machines", Map.of());
      } else {
         this.sendLocalized(sender, "commands.lag-machines-title", Map.of());
         machines.forEach(
            machine -> this.send(
               sender,
               "<gray>Machine Type: "
                  + machine.analysis().machine().type()
                  + " | World and Coordinates: "
                  + machine.location().getWorld().getName()
                  + " "
                  + machine.location().getBlockX()
                  + ","
                  + machine.location().getBlockY()
                  + ","
                  + machine.location().getBlockZ()
                  + " | Detection Reason: "
                  + machine.activityType()
                  + " ("
                  + machine.analysis().machine().type()
                  + ") | Freeze Status: "
                  + this.freezeStatus(machine.id())
                  + "</gray>"
            )
         );
      }
   }

   private void chunks(CommandSender sender) {
      Map<String, Integer> loaded = this.plugin.getChunkOptimizer().loadedChunksByWorld();
      loaded.forEach((world, count) -> this.send(sender, "<aqua>" + world + ": <white>" + count + " loaded chunks</white></aqua>"));
   }

   private void entities(CommandSender sender) {
      Map<String, PerformanceData.WorldPerformance> worlds = this.plugin.getEntityManager().latest();
      if (worlds.isEmpty()) {
         this.send(sender, "<yellow>Entity statistics will be available after the next world scan.</yellow>");
      } else {
         worlds.forEach(
            (name, data) -> this.send(
               sender,
               "<aqua>"
                  + name
                  + ": <white>"
                  + data.entities()
                  + " total; "
                  + data.mobs()
                  + " mobs; "
                  + data.villagers()
                  + " villagers; "
                  + data.items()
                  + " items; "
                  + data.projectiles()
                  + " projectiles</white></aqua>"
            )
         );
         PerformanceData latest = this.plugin.getPerformanceManager().latest();
         if (latest != null) {
            this.plugin
               .getEntityGovernor()
               .inspect(latest)
               .values()
               .forEach(
                  overload -> this.send(
                     sender,
                     "<yellow>" + overload.world() + " " + overload.category() + " overload: " + overload.count() + "/" + overload.limit() + ".</yellow>"
                  )
               );
         }
      }
   }

   private void memory(CommandSender sender) {
      PerformanceData data = this.plugin.getPerformanceManager().latest();
      if (data == null) {
         this.send(sender, "<yellow>Waiting for the first memory sample.</yellow>");
      } else {
         this.send(
            sender,
            "<aqua>Heap: <white>"
               + MemoryUtils.formatBytes(data.usedMemory())
               + " / "
               + MemoryUtils.formatBytes(data.maxMemory())
               + " ("
               + PerformanceUtils.format(data.memoryPercent())
               + "%)</white></aqua>"
         );
         PerformanceProfiler.Snapshot profile = this.plugin.getPerformanceProfiler().latest();
         if (profile != null) {
            this.send(
               sender,
               "<gray>GC collections/time: "
                  + profile.gcCount()
                  + " / "
                  + profile.gcMillis()
                  + "ms. No forced GC is performed; pressure does not prove a leak.</gray>"
            );
         }
      }
   }

   private void redstone(CommandSender sender, String[] args) {
      RedstoneManager redstone = this.plugin.getRedstoneManager();
      String action = args.length < 2 ? "status" : args[1].toLowerCase(Locale.ROOT);
      switch (action) {
         case "status" -> {
            List<String> off = Bukkit.getWorlds().stream().map(World::getName).filter(redstone::isWorldDisabled).toList();
            String state = off.isEmpty() ? "ON in all worlds" : (off.size() == Bukkit.getWorlds().size() ? "OFF in all worlds" : "OFF in " + String.join(", ", off));
            if (this.plugin.getProtectionManager().redstoneRestrictedByPerformance()) {
               state = state + " (paused right now: server under critical load)";
            }

            this.sendLocalized(sender, "commands.redstone-status", Map.of("state", state));
         }
         case "on", "off" -> {
            boolean enabled = action.equals("on");
            String world = args.length >= 3 ? args[2] : null;
            if (world == null) {
               redstone.setEnabled(enabled);
            } else {
               if (Bukkit.getWorld(world) == null) {
                  throw new IllegalArgumentException("Unknown world: " + world);
               }

               // Matching the global switch means "follow it", so drop the override instead of pinning the world.
               redstone.setWorldEnabled(world, enabled == redstone.enabled() ? null : Boolean.valueOf(enabled));
            }

            this.sendLocalized(sender, "commands.redstone-changed", Map.of("state", enabled ? "ON" : "OFF", "where", world == null ? "everywhere" : "in " + world));
         }
         default -> this.sendLocalized(sender, "commands.redstone-usage", Map.of());
      }
   }

   private String displayChunk(String key) {
      String[] parts = key.split(":");
      if (parts.length != 3) {
         return key;
      }

      try {
         World world = Bukkit.getWorld(UUID.fromString(parts[0]));
         return (world == null ? parts[0] : world.getName()) + " " + parts[1] + "," + parts[2];
      } catch (IllegalArgumentException exception) {
         return key;
      }
   }

   private void auto(CommandSender sender, String[] args) {
      if (args.length == 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
         boolean enabled = args[1].equalsIgnoreCase("on");
         this.plugin.getAutoOptimizationManager().setEnabled(enabled);
         this.send(sender, "<green>Automatic optimization " + (enabled ? "enabled" : "disabled") + ".</green>");
      } else {
         this.send(sender, "<yellow>Usage: /fireoptimizer auto <on|off></yellow>");
      }
   }

   private void scan(CommandSender sender) {
      this.plugin.getLagDetectionManager().processConfirmedMachines();
      List<LagMachineDetector.ConfirmedMachine> machines = this.plugin.getLagDetectionManager().recentConfirmed();
      this.sendLocalized(sender, "commands.scan-count", Map.of("count", machines.size()));
      machines.forEach(
         machine -> this.send(
            sender,
            "<gray>Machine Type: "
               + machine.analysis().machine().type()
               + " | World and Coordinates: "
               + machine.location().getWorld().getName()
               + " "
               + machine.location().getBlockX()
               + ","
               + machine.location().getBlockY()
               + ","
               + machine.location().getBlockZ()
               + " | Detection Reason: "
               + machine.activityType()
               + " ("
               + machine.analysis().machine().type()
               + ") | Freeze Status: "
               + this.freezeStatus(machine.id())
               + "</gray>"
         )
      );
   }

   private void inspect(CommandSender sender, String[] args) {
      if (args.length == 2 && !args[1].isBlank()) {
         String prefix = args[1].toLowerCase(Locale.ROOT);
         List<LagMachineDetector.ConfirmedMachine> matches = this.plugin
            .getLagDetectionManager()
            .recentConfirmed()
            .stream()
            .filter(machinex -> machinex.id().startsWith(prefix))
            .toList();
         if (matches.size() > 1) {
            throw new IllegalArgumentException("That ID is ambiguous; use more characters.");
         }

         if (matches.size() == 1) {
            LagMachineDetector.ConfirmedMachine machine = matches.getFirst();
            Location location = machine.location();
            this.send(sender, "<aqua>Machine " + machine.id() + "</aqua>");
            this.send(
               sender,
               "<gray>Type: "
                  + machine.analysis().machine().type()
                  + " | World: "
                  + location.getWorld().getName()
                  + " | Coordinates: "
                  + location.getBlockX()
                  + ","
                  + location.getBlockY()
                  + ","
                  + location.getBlockZ()
                  + "</gray>"
            );
            this.send(
               sender,
               "<gray>Reason: "
                  + machine.activityType()
                  + " activity confirmed "
                  + machine.analysis().events()
                  + "/"
                  + machine.analysis().threshold()
                  + " events | Components: "
                  + machine.analysis().machine().harmfulBlockCount()
                  + " | Owner: "
                  + machine.player()
                  + " | Freeze status: "
                  + this.freezeStatus(machine.id())
                  + "</gray>"
            );
         } else {
            FrozenMachine machine = this.plugin.getFreezeManager().find(prefix);
            if (machine == null) {
               throw new IllegalArgumentException("No detected or recorded machine matches that ID.");
            }

            this.send(sender, "<aqua>Machine " + machine.id() + "</aqua>");
            this.send(
               sender,
               "<gray>Type/reason: "
                  + machine.reason()
                  + " | World: "
                  + machine.world()
                  + " | Coordinates: "
                  + machine.x()
                  + ","
                  + machine.y()
                  + ","
                  + machine.z()
                  + " | Components: "
                  + machine.components().size()
                  + " | Freeze status: "
                  + machine.status()
                  + "</gray>"
            );
         }
      } else {
         throw new IllegalArgumentException("Usage: /fireoptimizer inspect <machine-id>");
      }
   }

   private void freeze(CommandSender sender, String[] args) {
      List<LagMachineDetector.ConfirmedMachine> candidates = this.plugin.getLagDetectionManager().recentConfirmed();
      if (args.length == 1) {
         if (candidates.isEmpty()) {
            this.sendLocalized(sender, "commands.freeze-none", Map.of());
         } else {
            this.sendLocalized(sender, "commands.freeze-title", Map.of());
            candidates.forEach(
               machinex -> this.send(
                  sender,
                  "<gray>"
                     + machinex.id()
                     + " | "
                     + machinex.analysis().machine().type()
                     + " | "
                     + machinex.location().getWorld().getName()
                     + " "
                     + machinex.location().getBlockX()
                     + ","
                     + machinex.location().getBlockY()
                     + ","
                     + machinex.location().getBlockZ()
                     + "</gray>"
               )
            );
            this.sendLocalized(sender, "commands.freeze-usage", Map.of());
         }
      } else {
         if (args.length != 2) {
            throw new IllegalArgumentException("Usage: /fireoptimizer freeze [machine-id]");
         }

         List<LagMachineDetector.ConfirmedMachine> matches = candidates.stream()
            .filter(machinex -> machinex.id().startsWith(args[1].toLowerCase(Locale.ROOT)))
            .toList();
         if (matches.size() != 1) {
            throw new IllegalArgumentException(
               matches.isEmpty() ? "No recently confirmed machine matches that ID." : "That ID is ambiguous; use more characters."
            );
         }

         LagMachineDetector.ConfirmedMachine machine = matches.getFirst();

         try {
            FreezeManager.FreezeResult result = this.plugin
               .getFreezeManager()
               .freeze(
                  machine.location(),
                  machine.analysis().machine(),
                  machine.analysis().machine().type(),
                  machine.analysis().machine().harmfulBlockCount(),
                  machine.analysis().severity()
               );
            this.sendLocalized(sender, "commands.freeze-complete", Map.of("id", result.machine().id(), "status", result.machine().status()));
         } catch (IllegalStateException exception) {
            throw new IllegalArgumentException("Could not freeze machine: " + exception.getMessage());
         }
      }
   }

   private void freezeAll(CommandSender sender) {
      int[] result = new int[]{0, 0};
      if (dev.firesmasher.fireoptimizer.util.Sched.DIALOGS) {
         result = new MachineDialogs(new DialogKit(this.plugin), player -> {}).freezeAllDetected();
      } else {
         for (var machine : this.plugin.getLagDetectionManager().recentConfirmed()) {
            try {
               this.plugin.getFreezeManager().freeze(machine.location(), machine.analysis().machine(), machine.analysis().machine().type(),
                  machine.analysis().machine().harmfulBlockCount(), machine.analysis().severity());
               result[0]++;
            } catch (IllegalStateException exception) {
               result[1]++;
            }
         }
      }

      this.sendLocalized(sender, "commands.freezeall-complete", Map.of("frozen", result[0], "failed", result[1]));
   }

   private void teleport(CommandSender sender, String[] args) {
      if (!(sender instanceof Player player)) {
         this.sendLocalized(sender, "error.player-only", Map.of());
         return;
      }

      if (args.length != 2) {
         this.sendLocalized(sender, "commands.tp-usage", Map.of());
         return;
      }

      World world = null;
      int x = 0;
      int y = 0;
      int z = 0;
      String id = null;
      FrozenMachine frozen = this.plugin.getFreezeManager().find(args[1]);
      if (frozen != null) {
         world = Bukkit.getWorld(frozen.worldId());
         x = frozen.x();
         y = frozen.y();
         z = frozen.z();
         id = frozen.id();
      } else {
         String prefix = args[1].toLowerCase(Locale.ROOT);
         List<LagMachineDetector.ConfirmedMachine> matches = this.plugin.getLagDetectionManager().recentConfirmed().stream().filter(m -> m.id().startsWith(prefix)).toList();
         if (matches.size() == 1) {
            Location at = matches.getFirst().location();
            world = at.getWorld();
            x = at.getBlockX();
            y = at.getBlockY();
            z = at.getBlockZ();
            id = matches.getFirst().id();
         }
      }

      if (world == null) {
         throw new IllegalArgumentException("No machine matches that ID.");
      }

      player.teleportAsync(MachineDialogs.safeSpot(world, x, y, z));
      this.sendLocalized(sender, "commands.tp-done", Map.of("id", id));
   }

   private void override(CommandSender sender, String[] args) {
      if (args.length != 2) {
         throw new IllegalArgumentException("Usage: /fireoptimizer override <confirmed-machine-id>");
      }

      String prefix = args[1].toLowerCase(Locale.ROOT);
      List<LagMachineDetector.ConfirmedMachine> matches = this.plugin
         .getLagDetectionManager()
         .recentConfirmed()
         .stream()
         .filter(machinex -> machinex.id().startsWith(prefix))
         .toList();
      if (matches.size() != 1) {
         throw new IllegalArgumentException(matches.isEmpty() ? "No recently confirmed machine matches that ID." : "That ID is ambiguous; use more characters.");
      }

      LagMachineDetector.ConfirmedMachine machine = matches.getFirst();

      try {
         FreezeManager.FreezeResult result = this.plugin
            .getFreezeManager()
            .freeze(
               machine.location(),
               machine.analysis().machine(),
               "Administrator override: " + machine.activityType(),
               machine.analysis().events(),
               machine.analysis().severity()
            );
         this.send(
            sender,
            "<yellow>Confirmed machine "
               + result.machine().id()
               + " freeze status: "
               + result.machine().status()
               + ". Override does not bypass detection confirmation.</yellow>"
         );
      } catch (IllegalStateException exception) {
         throw new IllegalArgumentException("Could not override freeze policy: " + exception.getMessage());
      }
   }

   private void unfreeze(CommandSender sender, String[] args) {
      FreezeManager manager = this.plugin.getFreezeManager();
      if (args.length == 1) {
         List<FrozenMachine> machines = manager.list();
         if (machines.isEmpty()) {
            this.sendLocalized(sender, "commands.unfreeze-none", Map.of());
         } else {
            this.sendLocalized(sender, "commands.unfreeze-title", Map.of());
            machines.forEach(
               machinex -> this.send(
                  sender,
                  "<gray>"
                     + machinex.id()
                     + " | "
                     + machinex.reason()
                     + " | "
                     + machinex.world()
                     + " "
                     + machinex.x()
                     + ","
                     + machinex.y()
                     + ","
                     + machinex.z()
                     + "</gray>"
               )
            );
            this.sendLocalized(sender, "commands.unfreeze-usage", Map.of());
         }
      } else {
         if (args.length != 2) {
            throw new IllegalArgumentException("Usage: /fireoptimizer unfreeze [machine-id]");
         }

         FrozenMachine machine = manager.find(args[1]);
         if (machine != null && manager.unfreeze(args[1])) {
            this.sendLocalized(sender, "commands.unfreeze-complete", Map.of("id", machine.id()));
         } else {
            throw new IllegalArgumentException("No frozen machine matches that ID.");
         }
      }
   }

   private void warnings(CommandSender sender, String[] args) {
      WarningManager manager = this.plugin.getWarningManager();
      if (args.length == 1 || args[1].equalsIgnoreCase("list")) {
         List<WarningManager.PlayerRecord> records = manager.records();
         if (records.isEmpty()) {
            this.send(sender, "<yellow>No warning records.</yellow>");
         } else {
            records.forEach(record -> this.send(sender, "<gray>" + record.name() + ": " + record.count() + "/" + manager.maximum() + " warnings.</gray>"));
         }

         this.send(sender, "<yellow>Usage: /fireoptimizer warnings <check|reset|set|add|remove> <player> [count]</yellow>");
      } else {
         if (args.length < 3) {
            throw new IllegalArgumentException("Usage: /fireoptimizer warnings <check|reset|set|add|remove> <player> [count]");
         }

         String action = args[1].toLowerCase(Locale.ROOT);
         String playerName = args[2];
         Player target = this.plugin.getServer().getPlayerExact(playerName);
         UUID playerId = target == null ? manager.findPlayer(playerName) : target.getUniqueId();
         if (playerId == null) {
            throw new IllegalArgumentException("No online player or saved warning record matches that name.");
         }

         String savedName = target == null ? manager.name(playerId) : target.getName();
         switch (action) {
            case "check":
               this.send(sender, "<aqua>" + savedName + ": " + manager.count(playerId) + "/" + manager.maximum() + " warnings.</aqua>");
               manager.history(playerId)
                  .stream()
                  .skip(Math.max(0L, manager.history(playerId).size() - 5L))
                  .forEach(
                     entry -> this.send(
                        sender,
                        "<gray>"
                           + historyValue((Map<?, ?>)entry, "time", "unknown")
                           + " | "
                           + historyValue((Map<?, ?>)entry, "type", "unknown")
                           + " | "
                           + historyValue((Map<?, ?>)entry, "world", "unknown")
                           + " "
                           + historyValue((Map<?, ?>)entry, "x", "?")
                           + ","
                           + historyValue((Map<?, ?>)entry, "y", "?")
                           + ","
                           + historyValue((Map<?, ?>)entry, "z", "?")
                           + "</gray>"
                     )
                  );
               break;
            case "reset":
               manager.reset(playerId);
               this.send(sender, "<green>Warning count reset for " + savedName + "; permanent history was retained.</green>");
               break;
            case "add":
            case "remove":
            case "set":
               if (args.length != 4) {
                  throw new IllegalArgumentException("Specify a non-negative warning count.");
               }

               int amount;
               try {
                  amount = Integer.parseInt(args[3]);
               } catch (NumberFormatException exception) {
                  throw new IllegalArgumentException("Warning count must be a whole number.");
               }

               if (amount < 0) {
                  throw new IllegalArgumentException("Warning count cannot be negative.");
               }
               int updated = switch (action) {
                  case "add" -> manager.adjust(playerId, savedName, Math.max(0, amount));
                  case "remove" -> manager.adjust(playerId, savedName, -amount);
                  default -> manager.set(playerId, savedName, amount);
               };
               this.send(sender, "<green>" + savedName + " now has " + updated + "/" + manager.maximum() + " warnings.</green>");
               break;
            default:
               throw new IllegalArgumentException("Use check, reset, set, add, or remove.");
         }
      }
   }

   private void profile(CommandSender sender, String[] args) {
      if (args.length == 1) {
         this.send(
            sender,
            "<aqua>Active optimization profile: <white>"
               + this.plugin.getAutoOptimizationManager().profile()
               + "</white> (adaptive level "
               + this.plugin.getAutoOptimizationManager().level()
               + "). Profiles: BALANCED, PERFORMANCE, EXTREME, CUSTOM.</aqua>"
         );
      } else if (args.length != 2) {
         this.send(sender, "<yellow>Usage: /fireoptimizer profile [balanced|performance|extreme|custom]</yellow>");
      } else {
         OptimizationProfile profile;
         try {
            profile = OptimizationProfile.valueOf(args[1].toUpperCase(Locale.ROOT));
         } catch (IllegalArgumentException exception) {
            this.send(sender, "<red>Unknown profile. Use balanced, performance, extreme, or custom.</red>");
            return;
         }

         this.plugin.getAutoOptimizationManager().setProfile(profile);
         this.send(sender, "<green>Optimization profile set to " + profile + ".</green>");
      }
   }

   private void diagnose(CommandSender sender) {
      PerformanceData data = this.plugin.getPerformanceManager().latest();
      if (data == null) {
         this.status(sender);
      } else {
         ServerLoadAnalyzer.Analysis analysis = this.plugin.getServerLoadAnalyzer().analyze(data);
         if ("CRITICAL".equalsIgnoreCase(analysis.severity())) {
            this.sendLocalized(sender, "status.critical-title", Map.of());
         }

         this.send(
            sender,
            "<aqua>Diagnosis: "
               + analysis.severity()
               + " | profile "
               + analysis.profile()
               + " | "
               + analysis.entities()
               + " entities | "
               + analysis.loadedChunks()
               + " loaded chunks | "
               + this.plugin.getLagDetectionManager().recentConfirmed().size()
               + " confirmed lag machines.</aqua>"
         );
         analysis.priorities()
            .forEach(
               priority -> this.send(sender, "<yellow>" + priority.severity() + " " + priority.category() + ": " + priority.recommendation() + "</yellow>")
            );
         this.plugin
            .getLagDetectionManager()
            .recentConfirmed()
            .forEach(
               machine -> this.send(
                  sender,
                  "<gray>Machine Type: "
                     + machine.analysis().machine().type()
                     + " | World and Coordinates: "
                     + machine.location().getWorld().getName()
                     + " "
                     + machine.location().getBlockX()
                     + ","
                     + machine.location().getBlockY()
                     + ","
                     + machine.location().getBlockZ()
                     + " | Freeze Status: "
                     + this.freezeStatus(machine.id())
                     + "</gray>"
               )
            );
      }
   }

   private void profiler(CommandSender sender) {
      PerformanceProfiler.Snapshot snapshot = this.plugin.getPerformanceProfiler().latest();
      if (snapshot == null) {
         this.send(sender, "<yellow>Profiler is waiting for its first sample.</yellow>");
      } else {
         PerformanceProfiler.Comparison delta = this.plugin.getPerformanceProfiler().compare(6);
         String cpuDelta = Double.isNaN(delta.cpuPercentDelta()) ? "unavailable" : PerformanceUtils.format(delta.cpuPercentDelta()) + "%";
         this.send(
            sender,
            "<aqua>TPS "
               + PerformanceUtils.format(snapshot.tps1m())
               + "/"
               + PerformanceUtils.format(snapshot.tps5m())
               + " | MSPT "
               + PerformanceUtils.format(snapshot.mspt())
               + " | heap "
               + MemoryUtils.formatBytes(snapshot.usedMemory())
               + " ("
               + PerformanceUtils.format(snapshot.memoryPercent())
               + "%) | CPU "
               + (snapshot.cpuPercent() < 0.0 ? "unavailable" : PerformanceUtils.format(snapshot.cpuPercent()) + "%")
               + ".</aqua>"
         );
         this.send(
            sender,
            "<gray>Entities/chunks: "
               + snapshot.entities()
               + "/"
               + snapshot.loadedChunks()
               + " | redstone updates: "
               + snapshot.redstoneUpdates()
               + " | active lag sources: "
               + snapshot.activeLagSources()
               + " | detections: "
               + snapshot.lagDetections()
               + " | GC count/time: "
               + snapshot.gcCount()
               + "/"
               + snapshot.gcMillis()
               + "ms.</gray>"
         );
         this.send(sender, "<gray>Plugin scheduler tasks pending: " + snapshot.pendingPluginTasks() + ".</gray>");
         this.send(
            sender,
            "<gray>Recent "
               + delta.sampleCount()
               + "-sample delta: TPS "
               + PerformanceUtils.format(delta.tpsDelta())
               + ", MSPT "
               + PerformanceUtils.format(delta.msptDelta())
               + ", RAM "
               + PerformanceUtils.format(delta.memoryPercentDelta())
               + " percentage points, CPU "
               + cpuDelta
               + ".</gray>"
         );
      }
   }

   private void history(CommandSender sender) {
      List<PerformanceProfiler.Snapshot> samples = this.plugin.getPerformanceProfiler().history();
      this.send(sender, "<aqua>Profiler history: " + samples.size() + " snapshots.</aqua>");
      samples.stream()
         .skip(Math.max(0L, samples.size() - 5L))
         .forEach(
            sample -> this.send(
               sender,
               "<gray>TPS "
                  + PerformanceUtils.format(sample.tps1m())
                  + ", MSPT "
                  + PerformanceUtils.format(sample.mspt())
                  + ", RAM "
                  + PerformanceUtils.format(sample.memoryPercent())
                  + "%, profile "
                  + sample.profile()
                  + ".</gray>"
            )
         );
      List<LagMachineDetector.ConfirmedMachine> machines = this.plugin.getLagDetectionManager().recentConfirmed();
      this.send(sender, "<yellow>Confirmed lag machines: " + machines.size() + ".</yellow>");
      machines.forEach(
         machine -> this.send(
            sender,
            "<gray>Machine Type: "
               + machine.analysis().machine().type()
               + " | World and Coordinates: "
               + machine.location().getWorld().getName()
               + " "
               + machine.location().getBlockX()
               + ","
               + machine.location().getBlockY()
               + ","
               + machine.location().getBlockZ()
               + " | Freeze Status: "
               + this.freezeStatus(machine.id())
               + "</gray>"
         )
      );
   }

   private void protection(CommandSender sender, String[] args) {
      if (args.length != 1 && !args[1].equalsIgnoreCase("status")) {
         if (args.length == 2 && (args[1].equalsIgnoreCase("on") || args[1].equalsIgnoreCase("off"))) {
            boolean enabled = args[1].equalsIgnoreCase("on");
            this.plugin.getProtectionManager().setEnabled(enabled);
            this.send(sender, "<green>Protection system " + (enabled ? "enabled" : "disabled") + ".</green>");
         } else {
            this.send(sender, "<yellow>Usage: /fireoptimizer protection [on|off|status]</yellow>");
         }
      } else {
         this.send(
            sender,
            "<aqua>Protection: "
               + (this.plugin.getProtectionManager().enabled() ? "ON" : "OFF")
               + " | current level: "
               + this.plugin.getProtectionManager().level()
               + ".</aqua>"
         );
      }
   }

   private void send(CommandSender sender, String message) {
      sender.sendMessage(MiniMessage.miniMessage().deserialize(this.plugin.getMessageManager().colorizeMiniMessage(this.plugin.getPrefix() + message)));
   }

   private void sendLocalized(CommandSender sender, String path, Map<String, ?> placeholders) {
      this.plugin.getMessageManager().send(sender, path, placeholders);
   }

   private String freezeStatus(String machineId) {
      FrozenMachine machine = this.plugin.getFreezeManager().find(machineId);
      return machine == null ? "NOT FROZEN" : machine.status();
   }

   private static String historyValue(Map<?, ?> entry, String key, String fallback) {
      Object value = entry.get(key);
      return value == null ? fallback : String.valueOf(value);
   }
}
