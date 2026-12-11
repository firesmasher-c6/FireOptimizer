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

package dev.firesmasher.fireoptimizer.manager;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.gui.DialogKit;
import dev.firesmasher.fireoptimizer.gui.MachineDialogs;
import dev.firesmasher.fireoptimizer.gui.RedstoneDialog;
import dev.firesmasher.fireoptimizer.gui.SettingsDialogs;
import dev.firesmasher.fireoptimizer.gui.WorldDialogs;
import dev.firesmasher.fireoptimizer.model.OptimizationResult;
import dev.firesmasher.fireoptimizer.model.PerformanceData;
import dev.firesmasher.fireoptimizer.util.MemoryUtils;
import dev.firesmasher.fireoptimizer.util.PerformanceUtils;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/**
 * The FireOptimizer menu, built on Paper's native Dialog API (Paper 1.21.6+).
 * <p>
 * The main dialog is a status board with one button per area. Each area opens its own dialog: machine intervention,
 * redstone switches, performance, worlds, warnings, and a Settings hub whose pages edit config.yml directly. Layout and
 * permissions come from the "gui" section of config.yml, all text from the lang file.
 */
@SuppressWarnings("UnstableApiUsage")
public final class GUIManager {
   private final FireOptimizer plugin;
   private final DialogKit kit;
   private final MachineDialogs machines;
   private final RedstoneDialog redstone;
   private final WorldDialogs worlds;
   private final SettingsDialogs settings;

   public GUIManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.kit = new DialogKit(plugin);
      Consumer<Player> main = this::open;
      this.machines = new MachineDialogs(this.kit, main);
      this.redstone = new RedstoneDialog(this.kit, main);
      this.worlds = new WorldDialogs(this.kit, main);
      this.settings = new SettingsDialogs(this.kit);
   }

   private FileConfiguration config() {
      return this.plugin.getConfiguration("config.yml");
   }

   public void open(Player player) {
      if (!this.config().getBoolean("gui.enabled", true)) {
         player.sendMessage(this.plugin.getMessageManager().prefixedComponent("gui.disabled", Map.of()));
      } else {
         this.kit.show(player, this.buildMain());
      }
   }

   private Dialog buildMain() {
      FileConfiguration config = this.config();
      int columns = Math.max(1, config.getInt("gui.columns", 2));
      List<ActionButton> buttons = new ArrayList<>();

      int frozen = this.plugin.getFreezeManager().activeCount();
      Component autoState = this.kit.text(this.plugin.getAutoOptimizationManager().enabled() ? "gui.state.on" : "gui.state.off");

      this.add(buttons, "performance", List.of(), player -> this.kit.show(player, this.worlds.performance()));
      this.add(buttons, "machines", List.of("frozen", frozen), player -> this.kit.show(player, this.machines.hub()));
      this.add(buttons, "redstone", List.of(), player -> this.kit.show(player, this.redstone.open()));
      this.add(buttons, "worlds", List.of(), player -> this.kit.show(player, this.worlds.worlds()));
      this.add(buttons, "auto-optimizer", List.of("state", autoState), this::toggleAuto);
      this.add(buttons, "optimize-now", List.of(), this::optimizeNow);
      this.add(buttons, "settings", List.of(), player -> this.kit.show(player, this.settings.hub(player, this::open)));
      this.add(buttons, "warnings", List.of(), player -> this.kit.show(player, this.worlds.warnings()));
      this.add(buttons, "reload", List.of(), this::reload);
      this.add(buttons, "refresh", List.of(), player -> this.open(player));

      ActionButton close = ActionButton.create(this.kit.text("gui.buttons.close.label"), null, this.kit.width(), null);
      return this.kit.list(this.kit.text("gui.title"), this.statusLines(), buttons, close, columns);
   }

   /** Adds one configurable button: skipped when disabled, permission-checked on click. */
   private void add(List<ActionButton> buttons, String id, List<Object> placeholders, Consumer<Player> action) {
      FileConfiguration config = this.config();
      if (!config.getBoolean("gui.buttons." + id + ".enabled", true)) {
         return;
      }

      String permission = config.getString("gui.buttons." + id + ".permission", "");
      Object[] values = placeholders.toArray();
      buttons.add(
         this.kit.button(
            this.kit.text("gui.buttons." + id + ".label", values),
            this.kit.text("gui.buttons." + id + ".tooltip", values),
            this.kit.width(),
            permission,
            action
         )
      );
   }

   private List<Component> statusLines() {
      MessageManager messages = this.plugin.getMessageManager();
      PerformanceData data = this.plugin.getPerformanceManager().latest();
      Map<String, PerformanceData.WorldPerformance> worlds = this.plugin.getEntityManager().latest();
      int chunks = this.plugin.getChunkOptimizer().loadedChunksByWorld().values().stream().mapToInt(Integer::intValue).sum();
      int entities = worlds.values().stream().mapToInt(PerformanceData.WorldPerformance::entities).sum();
      Component sampling = Component.text(messages.text("gui.status.sampling"));
      Component tps = data == null ? sampling : health(PerformanceUtils.format(data.tps1m()), data.tps1m() >= 19.0 ? 0 : data.tps1m() >= 15.0 ? 1 : 2);
      Component mspt = data == null ? sampling : health(PerformanceUtils.format(data.mspt()), data.mspt() <= 40.0 ? 0 : data.mspt() <= 50.0 ? 1 : 2);
      Component ram = data == null ? sampling : Component.text(MemoryUtils.formatBytes(data.usedMemory()) + " / " + MemoryUtils.formatBytes(data.maxMemory()));
      Component cpu = Component.text(data != null && !(data.cpuPercent() < 0.0) ? PerformanceUtils.format(data.cpuPercent()) + "%" : messages.text("gui.status.unavailable"));
      Component sources = data == null ? sampling : this.kit.text("gui.status.sources", "count", this.plugin.getLagDetectionManager().report(data).sources().size());
      int active = this.plugin.getLagDetectionManager().recentConfirmed().size();
      int frozen = this.plugin.getFreezeManager().activeCount();

      List<Component> lines = new ArrayList<>();
      lines.add(this.kit.text("gui.status.performance", "tps", tps, "mspt", mspt));
      lines.add(this.kit.text("gui.status.memory", "ram", ram, "cpu", cpu));
      lines.add(this.kit.text("gui.status.world", "chunks", chunks, "entities", entities));
      lines.add(this.kit.text("gui.status.machines", "active", active, "sources", sources));
      lines.add(this.kit.text("gui.status.frozen", "frozen", frozen, "state", this.redstoneState()));
      if (this.config().getBoolean("fireoptimizer.mob-ai-culling.enabled", false) || this.config().getBoolean("fireoptimizer.dynamic-distance.enabled", false)) {
         lines.add(
            this.kit.text(
               "gui.status.tuning",
               "sleeping", this.plugin.getFeatures().sleepingMobs(),
               "distance", this.kit.text(this.plugin.getFeatures().distanceReduced() ? "gui.state.reduced" : "gui.state.normal")
            )
         );
      }

      return lines;
   }

   /** 0 = healthy, 1 = strained, 2 = bad, shown in the theme's success / warning / critical colors. */
   private Component health(String value, int level) {
      return this.kit.text(level == 0 ? "gui.state.good" : level == 1 ? "gui.state.strained" : "gui.state.bad", "value", value);
   }

   private Component redstoneState() {
      RedstoneManager redstone = this.plugin.getRedstoneManager();
      if (this.plugin.getProtectionManager().redstoneRestrictedByPerformance()) {
         return this.kit.text("gui.state.redstone-paused");
      }

      long off = this.plugin.getServer().getWorlds().stream().filter(world -> redstone.isWorldDisabled(world.getName())).count();
      if (off == 0L) {
         return this.kit.text("gui.state.redstone-on");
      }

      return off == this.plugin.getServer().getWorlds().size()
         ? this.kit.text("gui.state.redstone-off")
         : this.kit.text("gui.state.redstone-partial", "count", off);
   }

   private void toggleAuto(Player player) {
      this.plugin.getAutoOptimizationManager().setEnabled(!this.plugin.getAutoOptimizationManager().enabled());
      this.open(player);
   }

   private void optimizeNow(Player player) {
      OptimizationResult result = this.plugin.getOptimizationManager().optimizeNow();
      this.kit.show(player, this.worlds.optimizeResult(result));
   }

   private void reload(Player player) {
      this.plugin.reloadPlugin();
      this.kit.tell(player, "reload.success");
      this.open(player);
   }
}
