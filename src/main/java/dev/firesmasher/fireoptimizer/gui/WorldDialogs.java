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

import dev.firesmasher.fireoptimizer.governor.EntityGovernor;
import dev.firesmasher.fireoptimizer.manager.WarningManager;
import dev.firesmasher.fireoptimizer.model.LagReport;
import dev.firesmasher.fireoptimizer.model.OptimizationResult;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.profiler.PerformanceProfiler;
import dev.firesmasher.fireoptimizer.util.MemoryUtils;
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Read-mostly pages: live performance numbers, per-world load, optimization results and warning records. */
@SuppressWarnings("UnstableApiUsage")
public final class WorldDialogs {
   private final DialogKit kit;
   private final Consumer<Player> backToMain;

   public WorldDialogs(DialogKit kit, Consumer<Player> backToMain) {
      this.kit = kit;
      this.backToMain = backToMain;
   }

   private ActionButton back() {
      return this.kit.button("gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), this.kit.width(), "", this.backToMain);
   }

   private ActionButton refresh(Consumer<Player> reopen) {
      return this.kit.button("gui.buttons.refresh.label", this.kit.text("gui.buttons.refresh.tooltip"), this.kit.width(), "", reopen);
   }

   // --------------------------------------------------------- performance ----

   public Dialog performance() {
      List<Component> lines = new ArrayList<>();
      PerformanceData data = this.kit.plugin().getPerformanceManager().latest();
      PerformanceProfiler.Snapshot snapshot = this.kit.plugin().getPerformanceProfiler().latest();

      if (data == null || snapshot == null) {
         lines.add(this.kit.text("gui.performance.waiting"));
      } else {
         PerformanceProfiler.Comparison comparison = this.kit.plugin().getPerformanceProfiler().compare(6);
         lines.add(this.kit.text("gui.performance.tps", "tps1", PerformanceUtils.format(data.tps1m()), "tps5", PerformanceUtils.format(data.tps5m())));
         lines.add(this.kit.text("gui.performance.mspt", "mspt", PerformanceUtils.format(data.mspt()), "delta", PerformanceUtils.format(comparison.msptDelta())));
         lines.add(
            this.kit.text(
               "gui.performance.memory",
               "used", MemoryUtils.formatBytes(snapshot.usedMemory()),
               "max", MemoryUtils.formatBytes(snapshot.maxMemory()),
               "percent", PerformanceUtils.format(data.memoryPercent())
            )
         );
         lines.add(this.kit.text("gui.performance.gc", "count", snapshot.gcCount(), "millis", snapshot.gcMillis()));
         lines.add(this.kit.text("gui.performance.world", "chunks", snapshot.loadedChunks(), "entities", snapshot.entities()));
         lines.add(
            this.kit.text(
               "gui.performance.level",
               "level", this.kit.plugin().getAutoOptimizationManager().level(),
               "profile", this.kit.plugin().getAutoOptimizationManager().profile(),
               "protection", this.kit.plugin().getProtectionManager().level()
            )
         );

         LagReport report = this.kit.plugin().getLagDetectionManager().report(data);
         if (report.sources().isEmpty()) {
            lines.add(this.kit.text("gui.performance.no-lag"));
         } else {
            LagReport.Source source = report.sources().getFirst();
            lines.add(
               this.kit.text(
                  "gui.performance.lag-source",
                  "type", source.detectionType(), "world", source.world(), "x", source.blockX(), "y", source.blockY(), "z", source.blockZ()
               )
            );
         }
      }

      return this.kit.list(
         this.kit.text("gui.performance.title"), lines, List.of(this.refresh(player -> this.kit.show(player, this.performance()))), this.back(), 1
      );
   }

   // -------------------------------------------------------------- worlds ----

   public Dialog worlds() {
      List<Component> lines = new ArrayList<>();
      Map<String, PerformanceData.WorldPerformance> worlds = this.kit.plugin().getEntityManager().latest();
      PerformanceData data = this.kit.plugin().getPerformanceManager().latest();

      if (worlds.isEmpty()) {
         lines.add(this.kit.text("gui.worlds.waiting"));
      }

      worlds.forEach((name, stats) -> {
         String redstone = this.kit.plugin().getRedstoneManager().isWorldDisabled(name) ? "OFF" : "ON";
         lines.add(
            this.kit.text(
               "gui.worlds.entry",
               "world", name, "chunks", stats.loadedChunks(), "entities", stats.entities(), "mobs", stats.mobs(),
               "items", stats.items(), "villagers", stats.villagers(), "redstone", redstone
            )
         );
      });

      Map<String, EntityGovernor.Overload> overloads = data == null ? Map.of() : this.kit.plugin().getEntityGovernor().inspect(data);
      overloads.values().forEach(overload -> lines.add(this.kit.text("gui.worlds.overload", "world", overload.world(), "category", overload.category(), "count", overload.count(), "limit", overload.limit())));

      List<ActionButton> buttons = new ArrayList<>();
      buttons.add(this.refresh(player -> this.kit.show(player, this.worlds())));
      buttons.add(
         this.kit.button(
            "gui.worlds.cleanup.label",
            this.kit.text("gui.worlds.cleanup.tooltip"),
            this.kit.width(),
            "fireoptimizer.optimize",
            player -> {
               boolean started = this.kit.plugin().getItemOptimizer().requestCleanup(true);
               this.kit.tell(player, started ? "gui.worlds.cleanup.started" : "gui.worlds.cleanup.not-started");
               this.kit.show(player, this.worlds());
            }
         )
      );
      return this.kit.list(this.kit.text("gui.worlds.title"), lines, buttons, this.back(), 2);
   }

   // ------------------------------------------------------------ optimize ----

   public Dialog optimizeResult(OptimizationResult result) {
      List<Component> lines = new ArrayList<>();
      lines.add(this.kit.text("gui.optimize.level", "level", result.level()));
      result.actions().forEach(action -> lines.add(Component.text("• " + action)));
      ActionButton ok = this.kit.button("gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), this.kit.width(), "", this.backToMain);
      return this.kit.notice(this.kit.text("gui.optimize.title"), lines, ok);
   }

   // ------------------------------------------------------------ warnings ----

   public Dialog warnings() {
      WarningManager manager = this.kit.plugin().getWarningManager();
      List<WarningManager.PlayerRecord> records = manager.records();
      List<ActionButton> buttons = new ArrayList<>();

      for (WarningManager.PlayerRecord record : records) {
         buttons.add(
            this.kit.button(
               this.kit.text("gui.warnings.entry.label", "player", record.name(), "count", record.count(), "max", manager.maximum()),
               this.kit.text("gui.warnings.entry.tooltip"),
               this.kit.wideWidth(),
               "fireoptimizer.warnings",
               player -> this.kit.show(player, this.warning(record))
            )
         );
      }

      Component line = this.kit.text(records.isEmpty() ? "gui.warnings.none" : "gui.warnings.hint");
      return this.kit.list(this.kit.text("gui.warnings.title"), List.of(line), buttons, this.back(), 1);
   }

   private Dialog warning(WarningManager.PlayerRecord record) {
      WarningManager manager = this.kit.plugin().getWarningManager();
      int width = this.kit.wideWidth();
      ActionButton reset = this.kit.button(
         "gui.warnings.reset.label",
         this.kit.text("gui.warnings.reset.tooltip"),
         width / 2,
         "fireoptimizer.warnings",
         player -> {
            manager.reset(record.id());
            this.kit.tell(player, "gui.warnings.reset.done", "player", record.name());
            this.kit.show(player, this.warnings());
         }
      );
      ActionButton back = this.kit.button(
         "gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), width / 2, "", player -> this.kit.show(player, this.warnings())
      );
      return this.kit.form(
         this.kit.text("gui.warnings.title"),
         List.of(this.kit.text("gui.warnings.detail", "player", record.name(), "count", manager.count(record.id()), "max", manager.maximum())),
         List.of(),
         reset,
         back
      );
   }
}
