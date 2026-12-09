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

import dev.firesmasher.fireoptimizer.util.Sched;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/**
 * Small helpers shared by every FireOptimizer dialog: message lookup, buttons that run on the main thread with a permission
 * check and click sound, and the three dialog shapes the menu uses (list, form, notice).
 */
@SuppressWarnings("UnstableApiUsage")
public final class DialogKit {
   /** Click callbacks are registered with the server; keep them short-lived so reopening a menu does not pile them up. */
   private static final Duration CALLBACK_LIFETIME = Duration.ofMinutes(15);
   private final FireOptimizer plugin;

   public DialogKit(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public FireOptimizer plugin() {
      return this.plugin;
   }

   public FileConfiguration config() {
      return this.plugin.getConfiguration("config.yml");
   }

   // ---------------------------------------------------------------- text ----

   public Component text(String path, Object... keyValues) {
      return this.plugin.getMessageManager().component(path, placeholders(keyValues));
   }

   /** Like {@link #text} but returns {@code fallback} instead of failing when messages.yml has no such entry. */
   public Component textOr(String path, String fallback, Object... keyValues) {
      try {
         return this.text(path, keyValues);
      } catch (IllegalArgumentException missing) {
         return Component.text(fallback);
      }
   }

   public void tell(Player player, String path, Object... keyValues) {
      this.plugin.getMessageManager().send(player, path, placeholders(keyValues));
   }

   public int width() {
      return Math.max(1, Math.min(1024, this.config().getInt("gui.button-width", 150)));
   }

   public int wideWidth() {
      return Math.max(this.width(), Math.min(1024, this.config().getInt("gui.wide-button-width", 300)));
   }

   private static Map<String, Object> placeholders(Object[] keyValues) {
      Map<String, Object> map = new LinkedHashMap<>();
      for (int i = 0; i + 1 < keyValues.length; i += 2) {
         map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
      }

      return map;
   }

   public static String age(long millis) {
      long seconds = Math.max(0L, millis / 1000L);
      if (seconds < 60L) {
         return seconds + "s";
      }

      long minutes = seconds / 60L;
      if (minutes < 60L) {
         return minutes + "m";
      }

      long hours = minutes / 60L;
      return hours < 48L ? hours + "h " + minutes % 60L + "m" : hours / 24L + "d " + hours % 24L + "h";
   }

   // ------------------------------------------------------------- buttons ----

   /**
    * A button that runs {@code action} on the main thread. {@code permission} (may be empty) is checked in addition to the
    * general menu permission, so a leaked dialog can never do more than the player is allowed to.
    */
   public ActionButton button(Component label, Component tooltip, int width, String permission, Consumer<Player> action) {
      return ActionButton.create(label, tooltip, width, this.click(permission, (player, values) -> action.accept(player), List.of()));
   }

   public ActionButton button(String labelPath, Component tooltip, int width, String permission, Consumer<Player> action) {
      return this.button(this.text(labelPath), tooltip, width, permission, action);
   }

   /** A button that first reads the given form inputs, then runs {@code action} on the main thread with their values. */
   public ActionButton formButton(Component label, Component tooltip, int width, String permission, List<Field> fields, BiConsumer<Player, Map<String, Object>> action) {
      return ActionButton.create(label, tooltip, width, this.click(permission, action, fields));
   }

   private DialogAction click(String permission, BiConsumer<Player, Map<String, Object>> action, List<Field> fields) {
      return DialogAction.customClick(
         (view, audience) -> {
            if (!(audience instanceof Player player)) {
               return;
            }

            // The response view is only valid inside this callback, so copy the values out before leaving it.
            Map<String, Object> values = new LinkedHashMap<>();
            if (view != null) {
               for (Field field : fields) {
                  Object value = field.read(view);
                  if (value != null) {
                     values.put(field.path(), value);
                  }
               }
            }

            Sched.entity(this.plugin, player, () -> this.run(player, permission, action, values));
         },
         ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(CALLBACK_LIFETIME).build()
      );
   }

   private void run(Player player, String permission, BiConsumer<Player, Map<String, Object>> action, Map<String, Object> values) {
      if (!player.isOnline()) {
         return;
      }

      FileConfiguration config = this.config();
      boolean allowed = player.hasPermission(config.getString("gui.permission", "fireoptimizer.gui")) && (permission.isEmpty() || player.hasPermission(permission));
      if (!allowed) {
         this.tell(player, "permission.action-denied");
         return;
      }

      try {
         action.accept(player, values);
      } catch (RuntimeException exception) {
         this.plugin.getLogger().warning("GUI action failed: " + exception);
         this.tell(player, "error.command-failed");
         return;
      }

      if (config.getBoolean("gui.click-sound.enabled", true)) {
         Sound sound = this.plugin.getSoundNotificationManager().resolve(config.getString("gui.click-sound.sound", "UI_BUTTON_CLICK"), Sound.UI_BUTTON_CLICK);
         float volume = (float)Math.max(0.0, Math.min(1.0, config.getDouble("gui.click-sound.volume", 0.5)));
         float pitch = (float)Math.max(0.5, Math.min(2.0, config.getDouble("gui.click-sound.pitch", 1.2)));
         player.playSound(player.getLocation(), sound, volume, pitch);
      }
   }

   // -------------------------------------------------------------- shapes ----

   private DialogBase base(Component title, List<Component> lines, List<DialogInput> inputs) {
      List<DialogBody> body = new ArrayList<>();
      for (Component line : lines) {
         body.add(DialogBody.plainMessage(line));
      }

      FileConfiguration config = this.config();
      return DialogBase.builder(title)
         .canCloseWithEscape(config.getBoolean("gui.can-close-with-escape", true))
         .pause(config.getBoolean("gui.pause-singleplayer", false))
         .body(body)
         .inputs(inputs)
         .build();
   }

   /** A grid of buttons with an exit button underneath. */
   public Dialog list(Component title, List<Component> lines, List<ActionButton> buttons, ActionButton exit, int columns) {
      if (buttons.isEmpty()) {
         // multiAction() rejects an empty button list ("actions cannot be empty"), so an empty list becomes a plain notice.
         return this.notice(title, lines, exit);
      }

      DialogBase base = this.base(title, lines, List.of());
      return Dialog.create(factory -> factory.empty().base(base).type(DialogType.multiAction(buttons, exit, Math.max(1, columns))));
   }

   /** Input fields with a primary (save) and secondary (back) button. */
   public Dialog form(Component title, List<Component> lines, List<DialogInput> inputs, ActionButton save, ActionButton back) {
      DialogBase base = this.base(title, lines, inputs);
      return Dialog.create(factory -> factory.empty().base(base).type(DialogType.confirmation(save, back)));
   }

   /** Read-only information with a single button. */
   public Dialog notice(Component title, List<Component> lines, ActionButton ok) {
      DialogBase base = this.base(title, lines, List.of());
      return Dialog.create(factory -> factory.empty().base(base).type(DialogType.notice(ok)));
   }

   public void show(Player player, Dialog dialog) {
      player.showDialog(dialog);
   }
}
