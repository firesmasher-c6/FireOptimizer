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

package dev.firesmasher.fireoptimizer.gui;

import dev.firesmasher.fireoptimizer.detector.LagMachineDetector;
import dev.firesmasher.fireoptimizer.freeze.FreezeManager;
import dev.firesmasher.fireoptimizer.model.FrozenMachine;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/** Machine intervention: browse frozen and detected machines, open one, freeze / unfreeze it or teleport to it. */
@SuppressWarnings("UnstableApiUsage")
public final class MachineDialogs {
   private static final String TELEPORT_PERMISSION = "fireoptimizer.teleport";
   private final DialogKit kit;
   private final Consumer<Player> backToMain;

   public MachineDialogs(DialogKit kit, Consumer<Player> backToMain) {
      this.kit = kit;
      this.backToMain = backToMain;
   }

   private FreezeManager freezer() {
      return this.kit.plugin().getFreezeManager();
   }

   private List<LagMachineDetector.ConfirmedMachine> detected() {
      Set<String> frozen = this.freezer().list().stream().map(FrozenMachine::id).collect(Collectors.toSet());
      return this.kit.plugin().getLagDetectionManager().recentConfirmed().stream().filter(machine -> !frozen.contains(machine.id())).toList();
   }

   private ActionButton back(Consumer<Player> target) {
      return this.kit.button("gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), this.kit.width(), "", target);
   }

   // ----------------------------------------------------------------- hub ----

   public Dialog hub() {
      int frozen = this.freezer().activeCount();
      int detected = this.detected().size();
      int width = this.kit.width();
      List<ActionButton> buttons = new ArrayList<>();
      buttons.add(
         this.kit.button(
            this.kit.text("gui.machines.buttons.frozen.label", "count", frozen),
            this.kit.text("gui.machines.buttons.frozen.tooltip"),
            width,
            "",
            player -> this.kit.show(player, this.frozenList())
         )
      );
      buttons.add(
         this.kit.button(
            this.kit.text("gui.machines.buttons.detected.label", "count", detected),
            this.kit.text("gui.machines.buttons.detected.tooltip"),
            width,
            "",
            player -> this.kit.show(player, this.detectedList())
         )
      );
      buttons.add(
         this.kit.button(
            "gui.machines.buttons.freeze-all.label",
            this.kit.text("gui.machines.buttons.freeze-all.tooltip"),
            width,
            "fireoptimizer.admin",
            player -> {
               int[] result = this.freezeAllDetected();
               this.kit.tell(player, "gui.machines.feedback.frozen-all", "done", result[0], "failed", result[1]);
               this.kit.show(player, this.hub());
            }
         )
      );
      buttons.add(
         this.kit.button(
            "gui.machines.buttons.unfreeze-all.label",
            this.kit.text("gui.machines.buttons.unfreeze-all.tooltip"),
            width,
            "fireoptimizer.admin",
            player -> {
               this.kit.tell(player, "gui.machines.feedback.unfrozen-all", "count", this.freezer().unfreezeAll());
               this.kit.show(player, this.hub());
            }
         )
      );
      return this.kit.list(
         this.kit.text("gui.machines.title"),
         List.of(this.kit.text("gui.machines.intro", "frozen", frozen, "detected", detected)),
         buttons,
         this.back(this.backToMain),
         2
      );
   }

   // --------------------------------------------------------------- lists ----

   public Dialog frozenList() {
      List<ActionButton> buttons = new ArrayList<>();
      for (FrozenMachine machine : this.freezer().list()) {
         buttons.add(
            this.kit.button(
               this.kit.text("gui.machines.entry.label", "id", machine.id()),
               this.kit.text(
                  "gui.machines.entry.frozen-tooltip",
                  "type", machine.reason(),
                  "status", machine.status(),
                  "age", DialogKit.age(System.currentTimeMillis() - machine.frozenAt()),
                  "components", machine.components().size()
               ),
               this.kit.wideWidth(),
               "",
               player -> this.kit.show(player, this.frozenDetail(machine.id()))
            )
         );
      }

      Component line = this.kit.text(buttons.isEmpty() ? "gui.machines.none-frozen" : "gui.machines.frozen-hint");
      return this.kit.list(this.kit.text("gui.machines.frozen-title"), List.of(line), buttons, this.back(player -> this.kit.show(player, this.hub())), 1);
   }

   public Dialog detectedList() {
      List<ActionButton> buttons = new ArrayList<>();
      for (LagMachineDetector.ConfirmedMachine machine : this.detected()) {
         buttons.add(
            this.kit.button(
               this.kit.text("gui.machines.entry.label", "id", machine.id()),
               this.kit.text(
                  "gui.machines.entry.detected-tooltip",
                  "type", machine.analysis().machine().type(),
                  "severity", machine.analysis().severity(),
                  "owner", owner(machine.player()),
                  "components", machine.analysis().machine().components().size()
               ),
               this.kit.wideWidth(),
               "",
               player -> this.kit.show(player, this.detectedDetail(machine.id()))
            )
         );
      }

      Component line = this.kit.text(buttons.isEmpty() ? "gui.machines.none-detected" : "gui.machines.detected-hint");
      return this.kit.list(this.kit.text("gui.machines.detected-title"), List.of(line), buttons, this.back(player -> this.kit.show(player, this.hub())), 1);
   }

   // ------------------------------------------------------------- details ----

   private Dialog frozenDetail(String id) {
      FrozenMachine machine = this.freezer().find(id);
      if (machine == null) {
         return this.gone();
      }

      List<Component> lines = List.of(
         this.kit.text("gui.machines.detail.id", "id", machine.id()),
         this.kit.text("gui.machines.detail.status", "status", machine.status()),
         this.kit.text("gui.machines.detail.type", "type", machine.reason()),
         this.kit.text(
            "gui.machines.detail.location",
            "world", machine.world(), "x", machine.x(), "y", machine.y(), "z", machine.z(), "cx", machine.chunkX(), "cz", machine.chunkZ()
         ),
         this.kit.text("gui.machines.detail.components", "components", machine.components().size()),
         this.kit.text("gui.machines.detail.severity", "severity", machine.severity(), "activity", machine.activityLevel()),
         this.kit.text("gui.machines.detail.age", "age", DialogKit.age(System.currentTimeMillis() - machine.frozenAt()))
      );

      List<ActionButton> buttons = new ArrayList<>();
      buttons.add(
         this.kit.button(
            "gui.machines.buttons.unfreeze.label",
            this.kit.text("gui.machines.buttons.unfreeze.tooltip"),
            this.kit.width(),
            "fireoptimizer.admin",
            player -> {
               boolean done = this.freezer().unfreeze(machine.id());
               this.kit.tell(player, done ? "gui.machines.feedback.unfrozen" : "gui.machines.feedback.gone", "id", machine.id());
               this.kit.show(player, this.frozenList());
            }
         )
      );
      buttons.add(this.teleportButton(machine.worldId(), machine.x(), machine.y(), machine.z()));
      return this.kit.list(
         this.kit.text("gui.machines.detail.title"), lines, buttons, this.back(player -> this.kit.show(player, this.frozenList())), 2
      );
   }

   private Dialog detectedDetail(String id) {
      LagMachineDetector.ConfirmedMachine machine = this.detected().stream().filter(candidate -> candidate.id().equals(id)).findFirst().orElse(null);
      if (machine == null) {
         return this.gone();
      }

      Location at = machine.location();
      List<Component> lines = List.of(
         this.kit.text("gui.machines.detail.id", "id", machine.id()),
         this.kit.text("gui.machines.detail.status", "status", this.kit.text("gui.machines.detail.not-frozen")),
         this.kit.text("gui.machines.detail.type", "type", machine.analysis().machine().type()),
         this.kit.text(
            "gui.machines.detail.location",
            "world", at.getWorld().getName(), "x", at.getBlockX(), "y", at.getBlockY(), "z", at.getBlockZ(), "cx", at.getBlockX() >> 4, "cz", at.getBlockZ() >> 4
         ),
         this.kit.text("gui.machines.detail.components", "components", machine.analysis().machine().components().size()),
         this.kit.text("gui.machines.detail.severity", "severity", machine.analysis().severity(), "activity", machine.analysis().events()),
         this.kit.text(
            "gui.machines.detail.events", "activity", machine.activityType(), "events", machine.analysis().events(), "threshold", machine.analysis().threshold()
         ),
         this.kit.text("gui.machines.detail.owner", "owner", owner(machine.player()))
      );

      List<ActionButton> buttons = new ArrayList<>();
      buttons.add(
         this.kit.button(
            "gui.machines.buttons.freeze.label",
            this.kit.text("gui.machines.buttons.freeze.tooltip"),
            this.kit.width(),
            "fireoptimizer.admin",
            player -> this.freeze(player, machine)
         )
      );
      buttons.add(this.teleportButton(at.getWorld().getUID(), at.getBlockX(), at.getBlockY(), at.getBlockZ()));
      return this.kit.list(
         this.kit.text("gui.machines.detail.title"), lines, buttons, this.back(player -> this.kit.show(player, this.detectedList())), 2
      );
   }

   /** Freezes every detected machine still running; returns {frozen, failed}. */
   public int[] freezeAllDetected() {
      int done = 0;
      int failed = 0;
      for (LagMachineDetector.ConfirmedMachine machine : this.detected()) {
         try {
            this.freezer()
               .freeze(
                  machine.location(),
                  machine.analysis().machine(),
                  machine.analysis().machine().type(),
                  machine.analysis().machine().harmfulBlockCount(),
                  machine.analysis().severity()
               );
            done++;
         } catch (IllegalStateException exception) {
            failed++;
         }
      }

      return new int[]{done, failed};
   }

   private void freeze(Player player, LagMachineDetector.ConfirmedMachine machine) {
      try {
         FreezeManager.FreezeResult result = this.freezer()
            .freeze(
               machine.location(),
               machine.analysis().machine(),
               machine.analysis().machine().type(),
               machine.analysis().machine().harmfulBlockCount(),
               machine.analysis().severity()
            );
         this.kit.tell(player, "gui.machines.feedback.frozen", "id", result.machine().id(), "status", result.machine().status());
         this.kit.show(player, this.frozenDetail(result.machine().id()));
      } catch (IllegalStateException exception) {
         this.kit.tell(player, "gui.machines.feedback.freeze-failed", "reason", String.valueOf(exception.getMessage()));
         this.kit.show(player, this.detectedList());
      }
   }

   private Dialog gone() {
      ActionButton ok = this.kit.button(
         "gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), this.kit.width(), "", player -> this.kit.show(player, this.hub())
      );
      return this.kit.notice(this.kit.text("gui.machines.title"), List.of(this.kit.text("gui.machines.feedback.gone-body")), ok);
   }

   // ------------------------------------------------------------ teleport ----

   private ActionButton teleportButton(UUID worldId, int x, int y, int z) {
      return this.kit.button(
         "gui.machines.buttons.teleport.label",
         this.kit.text("gui.machines.buttons.teleport.tooltip"),
         this.kit.width(),
         TELEPORT_PERMISSION,
         player -> {
            World world = Bukkit.getWorld(worldId);
            if (world == null) {
               this.kit.tell(player, "gui.machines.feedback.gone", "id", "");
               return;
            }

            player.teleportAsync(safeSpot(world, x, y, z));
            this.kit.tell(player, "gui.machines.feedback.teleported", "x", x, "y", y, "z", z);
         }
      );
   }

   /** Somewhere to stand next to the machine: the first spot above it with solid ground and two free blocks. */
   public static Location safeSpot(World world, int x, int y, int z) {
      for (int dy = 1; dy <= 16; dy++) {
         Block ground = world.getBlockAt(x, y + dy - 1, z);
         Block feet = world.getBlockAt(x, y + dy, z);
         Block head = world.getBlockAt(x, y + dy + 1, z);
         if (ground.getType().isSolid() && feet.isPassable() && !feet.isLiquid() && head.isPassable() && !head.isLiquid()) {
            return new Location(world, x + 0.5, y + dy, z + 0.5);
         }
      }

      return new Location(world, x + 0.5, world.getHighestBlockYAt(x, z) + 1, z + 0.5);
   }

   private static String owner(String player) {
      return player == null || player.isBlank() ? "Unknown" : player;
   }
}
