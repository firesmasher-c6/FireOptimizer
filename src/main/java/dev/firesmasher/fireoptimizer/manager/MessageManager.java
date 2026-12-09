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

package dev.firesmasher.fireoptimizer.manager;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

public final class MessageManager {
   private static final Pattern HEX_COLOR = Pattern.compile("&#([A-Fa-f0-9]{6})");
   private static final Pattern HEX_VALUE = Pattern.compile("#[A-Fa-f0-9]{6}");
   private static final Pattern LEGACY_COLOR = Pattern.compile("&([0-9A-FK-ORX])", 2);
   private static final Pattern MINI_MESSAGE_COLOR = Pattern.compile(
      "(</?)(black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|dark_gray|blue|green|aqua|red|light_purple|yellow|white)(>)", 2
   );
   private static final LegacyComponentSerializer COLOR_SERIALIZER = LegacyComponentSerializer.builder().character('§').hexColors().build();
   private final FireOptimizer plugin;
   private static final String FILE_NAME = "messages.yml";
   private final File file;
   private YamlConfiguration messages;
   private YamlConfiguration bundledDefaults;

   public MessageManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.file = new File(plugin.getDataFolder(), FILE_NAME);
      this.reload();
   }

   public void reload() {
      this.migrateOldFileName();
      boolean createFromDefaults = !this.file.exists();
      if (createFromDefaults) {
         this.plugin.saveResource(FILE_NAME, false);
      }

      try {
         YamlConfiguration loaded = new YamlConfiguration();
         loaded.options().parseComments(true);
         loaded.load(this.file);
         InputStream resource = this.plugin.getResource(FILE_NAME);
         if (resource == null) {
            throw new IllegalStateException("Bundled " + FILE_NAME + " is missing from the plugin JAR.");
         }

         YamlConfiguration defaults = new YamlConfiguration();
         defaults.options().parseComments(true);

         try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
            defaults.load(reader);
         }

         this.bundledDefaults = defaults;
         Set<String> existing = new HashSet<>(loaded.getKeys(true));
         loaded.addDefaults(defaults);
         loaded.options().copyDefaults(true);
         for (String path : defaults.getKeys(true)) {
            if (!existing.contains(path) && !loaded.getComments(path).equals(defaults.getComments(path))) {
               loaded.setComments(path, defaults.getComments(path));
            }
         }

         loaded.save(this.file);
         this.messages = loaded;
      } catch (IOException | InvalidConfigurationException exception) {
         this.plugin.getLogger().log(Level.SEVERE, "Could not load " + FILE_NAME + ".", exception);
         throw new IllegalStateException("Could not load " + FILE_NAME + ".", exception);
      }
   }

   /** Older builds called the file message.yml; keep the server owner's edits by renaming it once. */
   private void migrateOldFileName() {
      File old = new File(this.plugin.getDataFolder(), "message.yml");
      if (old.isFile() && !this.file.exists()) {
         try {
            Files.move(old.toPath(), this.file.toPath());
            this.plugin.getLogger().info("Renamed message.yml to " + FILE_NAME + ".");
         } catch (IOException exception) {
            this.plugin.getLogger().log(Level.WARNING, "Could not rename message.yml to " + FILE_NAME + "; using defaults.", exception);
         }
      }
   }

   public Component component(String path, Map<String, ?> placeholders) {
      String template = this.messages.getString(path);
      if (template == null) {
         throw new IllegalArgumentException("Unknown messages.yml entry: " + path);
      }

      Component component = deserializeColors(template);

      for (Entry<String, ?> placeholder : placeholders.entrySet()) {
         Component replacementComponent = (Component)(placeholder.getValue() instanceof Component componentValue
            ? componentValue
            : Component.text(String.valueOf(placeholder.getValue())));
         TextReplacementConfig replacement = (TextReplacementConfig)TextReplacementConfig.builder()
            .matchLiteral("{" + placeholder.getKey() + "}")
            .replacement(replacementComponent)
            .build();
         component = component.replaceText(replacement);
      }

      return component;
   }

   /** A plain string with {placeholders} filled in; the caller decides how to format it (e.g. MiniMessage). */
   public String format(String path, Map<String, ?> placeholders) {
      String value = this.text(path);

      for (Entry<String, ?> placeholder : placeholders.entrySet()) {
         value = value.replace("{" + placeholder.getKey() + "}", String.valueOf(placeholder.getValue()));
      }

      return value;
   }

   public List<String> textList(String path) {
      return this.messages.getStringList(path);
   }

   public String text(String path) {
      String value = this.messages.getString(path);
      if (value == null) {
         throw new IllegalArgumentException("Unknown messages.yml entry: " + path);
      } else {
         return value;
      }
   }

   static Component deserializeColors(String text) {
      Matcher hexMatcher = HEX_COLOR.matcher(text);
      StringBuilder formatted = new StringBuilder();

      while (hexMatcher.find()) {
         String hex = hexMatcher.group(1);
         StringBuilder legacyHex = new StringBuilder("§x");

         for (char digit : hex.toCharArray()) {
            legacyHex.append('§').append(digit);
         }

         hexMatcher.appendReplacement(formatted, Matcher.quoteReplacement(legacyHex.toString()));
      }

      hexMatcher.appendTail(formatted);
      Matcher legacyMatcher = LEGACY_COLOR.matcher(formatted);
      StringBuffer sectionColors = new StringBuffer();

      while (legacyMatcher.find()) {
         legacyMatcher.appendReplacement(sectionColors, Matcher.quoteReplacement("§" + legacyMatcher.group(1)));
      }

      legacyMatcher.appendTail(sectionColors);
      return COLOR_SERIALIZER.deserialize(sectionColors.toString());
   }

   public Component prefixedComponent(String path, Map<String, ?> placeholders) {
      return this.component("prefix", Map.of()).append(this.component(path, placeholders));
   }

   public String colorizeMiniMessage(String text) {
      Matcher matcher = MINI_MESSAGE_COLOR.matcher(text);
      StringBuffer colorized = new StringBuffer();

      while (matcher.find()) {
         String colorName = matcher.group(2).toLowerCase(Locale.ROOT);

         String colorKey = switch (colorName) {
            case "black", "gray", "dark_gray" -> "muted";
            case "dark_blue", "dark_aqua", "blue", "aqua", "dark_purple", "light_purple" -> "info";
            case "dark_green", "green" -> "success";
            case "dark_red", "red" -> "critical";
            case "gold", "yellow" -> "warning";
            case "white" -> "value";
            default -> throw new IllegalStateException("Unsupported MiniMessage color: " + colorName);
         };
         String color = this.messages.getString("colors." + colorKey);
         if (color == null || !HEX_VALUE.matcher(color).matches()) {
            throw new IllegalStateException("Invalid messages.yml color: colors." + colorKey);
         }

         String tag = matcher.group(1).equals("</") ? "</" + color + ">" : "<" + color + ">";
         matcher.appendReplacement(colorized, Matcher.quoteReplacement(tag));
      }

      matcher.appendTail(colorized);
      return colorized.toString();
   }

   public void send(CommandSender sender, String path, Map<String, ?> placeholders) {
      sender.sendMessage(this.prefixedComponent(path, placeholders));
   }
}
