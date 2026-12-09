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

import dev.firesmasher.fireoptimizer.model.OptimizationProfile;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/** The Settings hub and the editable pages behind it: sliders, toggles and drop-downs that write straight to config.yml. */
@SuppressWarnings("UnstableApiUsage")
public final class SettingsDialogs {
   private final DialogKit kit;

   public SettingsDialogs(DialogKit kit) {
      this.kit = kit;
   }

   private String permission() {
      return this.kit.config().getString("gui.settings-permission", "fireoptimizer.admin");
   }

   /** The list of setting pages. */
   public Dialog hub(Player player, Consumer<Player> backToMain) {
      List<ActionButton> buttons = new ArrayList<>();
      int width = this.kit.width();
      for (SettingsCatalog.Category category : SettingsCatalog.CATEGORIES) {
         String base = "gui.settings.categories." + category.id();
         buttons.add(
            this.kit.button(
               this.kit.text(base + ".label"),
               this.kit.text(base + ".tooltip"),
               width,
               this.permission(),
               viewer -> this.kit.show(viewer, this.page(category, backToMain))
            )
         );
      }

      ActionButton back = this.kit.button("gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), width, "", backToMain);
      return this.kit.list(
         this.kit.text("gui.settings.title"),
         List.of(this.kit.text("gui.settings.intro")),
         buttons,
         back,
         Math.max(1, this.kit.config().getInt("gui.columns", 2))
      );
   }

   /** One editable page. */
   public Dialog page(SettingsCatalog.Category category, Consumer<Player> backToMain) {
      FileConfiguration config = this.kit.config();
      String base = "gui.settings.categories." + category.id();
      List<DialogInput> inputs = new ArrayList<>();

      for (Field field : category.fields()) {
         Component label = this.kit.textOr("gui.settings.fields." + category.id() + "." + field.id(), field.path());
         switch (field.kind()) {
            case TOGGLE -> inputs.add(DialogInput.bool(field.key(), label).initial(config.getBoolean(field.path(), false)).build());
            case INTEGER, DECIMAL -> {
               double current = Math.max(field.min(), Math.min(field.max(), config.getDouble(field.path(), field.min())));
               inputs.add(
                  DialogInput.numberRange(field.key(), label, (float)field.min(), (float)field.max())
                     .step((float)field.step())
                     .initial((float)current)
                     .width(300)
                     .build()
               );
            }
            case CHOICE -> {
               String current = config.getString(field.path(), field.options().getFirst());
               boolean matched = field.options().stream().anyMatch(option -> option.equalsIgnoreCase(current));
               List<SingleOptionDialogInput.OptionEntry> entries = new ArrayList<>();
               for (int i = 0; i < field.options().size(); i++) {
                  String option = field.options().get(i);
                  boolean initial = matched ? option.equalsIgnoreCase(current) : i == 0;
                  entries.add(SingleOptionDialogInput.OptionEntry.create(option, this.kit.textOr("gui.settings.choices." + option.toLowerCase(Locale.ROOT), option), initial));
               }

               inputs.add(DialogInput.singleOption(field.key(), label, entries).build());
            }
         }
      }

      int width = this.kit.wideWidth();
      ActionButton save = this.kit.formButton(
         this.kit.text("gui.buttons.save.label"),
         this.kit.text("gui.buttons.save.tooltip"),
         width / 2,
         this.permission(),
         category.fields(),
         (player, values) -> {
            int changed = this.apply(category.fields(), values);
            this.kit.tell(player, changed == 0 ? "gui.settings.unchanged" : "gui.settings.saved", "count", changed);
            this.kit.show(player, this.page(category, backToMain));
         }
      );
      ActionButton back = this.kit.button(
         "gui.buttons.back.label", this.kit.text("gui.buttons.back.tooltip"), width / 2, "", player -> this.kit.show(player, this.hub(player, backToMain))
      );
      return this.kit.form(this.kit.text(base + ".title"), List.of(this.kit.text(base + ".description")), inputs, save, back);
   }

   /** Writes every changed value, runs the live hooks, saves once and returns how many settings changed. */
   private int apply(List<Field> fields, Map<String, Object> values) {
      FileConfiguration config = this.kit.config();
      int changed = 0;

      for (Field field : fields) {
         Object wanted = values.get(field.path());
         if (wanted == null) {
            continue;
         }

         if (field.kind() == Field.Kind.CHOICE) {
            wanted = String.valueOf(wanted).toUpperCase(Locale.ROOT);
         }

         Object current = config.get(field.path());
         if (sameValue(current, wanted)) {
            continue;
         }

         config.set(field.path(), wanted);
         changed++;
         this.hook(field.path(), wanted);
      }

      if (changed > 0) {
         try {
            this.kit.plugin().getDataManager().save("config.yml");
         } catch (IOException exception) {
            throw new IllegalStateException("Could not save config.yml", exception);
         }

         this.kit.plugin().getRedstoneManager().invalidate();
         this.kit.plugin().getFeatures().reload();
      }

      return changed;
   }

   /** A few settings are cached or carry side effects in their manager, so they are routed through it. */
   private void hook(String path, Object value) {
      switch (path) {
         case "auto-optimization.enabled" -> this.kit.plugin().getAutoOptimizationManager().setEnabled((Boolean)value);
         case "optimization-profiles.active" -> this.kit.plugin().getAutoOptimizationManager().setProfile(OptimizationProfile.parse(String.valueOf(value)));
         case "protection.enabled" -> this.kit.plugin().getProtectionManager().setEnabled((Boolean)value);
         default -> {
         }
      }
   }

   private static boolean sameValue(Object current, Object wanted) {
      if (current == null) {
         return false;
      }

      if (current instanceof Number a && wanted instanceof Number b) {
         return Math.abs(a.doubleValue() - b.doubleValue()) < 0.0001;
      }

      return String.valueOf(current).equalsIgnoreCase(String.valueOf(wanted));
   }
}
