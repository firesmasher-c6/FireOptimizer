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

import dev.firesmasher.fireoptimizer.manager.RedstoneManager;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Redstone switches: one global toggle, one toggle per loaded world, and the "pause under critical load" option. */
@SuppressWarnings("UnstableApiUsage")
public final class RedstoneDialog {
   private static final String GLOBAL = "redstone.enabled";
   private static final String ON_CRITICAL = "protection.redstone-on-critical";
   private static final String WORLD_PREFIX = "redstone-world-";
   private final DialogKit kit;
   private final Consumer<Player> backToMain;

   public RedstoneDialog(DialogKit kit, Consumer<Player> backToMain) {
      this.kit = kit;
      this.backToMain = backToMain;
   }

   public Dialog open() {
      RedstoneManager redstone = this.kit.plugin().getRedstoneManager();
      List<World> worlds = this.kit.plugin().getServer().getWorlds();
      List<String> names = worlds.stream().map(World::getName).toList();

      List<Component> lines = new ArrayList<>();
      lines.add(this.kit.text("gui.redstone.intro"));
      if (this.kit.plugin().getProtectionManager().redstoneRestrictedByPerformance()) {
         lines.add(this.kit.text("gui.redstone.paused"));
      }

      lines.add(this.kit.text("gui.redstone.hot", "count", redstone.hotspots().size()));

      List<DialogInput> inputs = new ArrayList<>();
      List<Field> fields = new ArrayList<>();
      inputs.add(DialogInput.bool(Field.key(GLOBAL), this.kit.text("gui.redstone.global")).initial(redstone.enabled()).build());
      fields.add(Field.toggle("global", GLOBAL));

      for (int i = 0; i < names.size(); i++) {
         String key = WORLD_PREFIX + i;
         inputs.add(DialogInput.bool(Field.key(key), this.kit.text("gui.redstone.world", "world", names.get(i))).initial(!redstone.isWorldDisabled(names.get(i))).build());
         fields.add(Field.toggle("world-" + i, key));
      }

      inputs.add(
         DialogInput.bool(Field.key(ON_CRITICAL), this.kit.text("gui.redstone.on-critical"))
            .initial(this.kit.config().getBoolean(ON_CRITICAL, true))
            .build()
      );
      fields.add(Field.toggle("on-critical", ON_CRITICAL));

      int width = this.kit.wideWidth();
      ActionButton save = this.kit.formButton(
         this.kit.text("gui.buttons.save.label"),
         this.kit.text("gui.redstone.save-tooltip"),
         width / 2,
         "fireoptimizer.redstone",
         fields,
         (player, values) -> {
            this.save(names, values);
            this.kit.tell(player, "gui.redstone.saved");
            this.kit.show(player, this.open());
         }
      );
      ActionButton back = this.kit.button("gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), width / 2, "", this.backToMain);
      return this.kit.form(this.kit.text("gui.redstone.title"), lines, inputs, save, back);
   }

   private void save(List<String> names, Map<String, Object> values) {
      RedstoneManager redstone = this.kit.plugin().getRedstoneManager();
      boolean global = values.get(GLOBAL) instanceof Boolean value ? value : redstone.enabled();
      Map<String, Boolean> wanted = new LinkedHashMap<>();

      for (int i = 0; i < names.size(); i++) {
         Object value = values.get(WORLD_PREFIX + i);
         if (value instanceof Boolean flag) {
            wanted.put(names.get(i), flag);
         }
      }

      if (values.get(ON_CRITICAL) instanceof Boolean onCritical) {
         this.kit.config().set(ON_CRITICAL, onCritical);
      }

      // apply() writes config.yml, so the critical-load option set above is saved with it.
      redstone.apply(global, wanted);
   }
}
