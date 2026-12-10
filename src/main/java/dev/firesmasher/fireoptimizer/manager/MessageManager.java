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
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

public final class MessageManager {
   private static final Pattern HEX_VALUE = Pattern.compile("#[A-Fa-f0-9]{6}");
   private static final Pattern MINI_MESSAGE_COLOR = Pattern.compile(
      "(</?)(black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|dark_gray|blue|green|aqua|red|light_purple|yellow|white)(>)", 2
   );
   private final FireOptimizer plugin;
   public static final String DEFAULT_LANGUAGE = "en_us";
   private static final Pattern LANGUAGE_CODE = Pattern.compile("[a-z]{2,3}_[a-z]{2,4}");
   private final File langFolder;
   private YamlConfiguration messages;
   private YamlConfiguration bundledDefaults;
   private String language = DEFAULT_LANGUAGE;

   public MessageManager(FireOptimizer plugin) {
      this.plugin = plugin;
      this.langFolder = new File(plugin.getDataFolder(), "lang");
      this.reload();
   }

   /** The language code in use, e.g. en_us. */
   public String language() {
      return this.language;
   }

   /** Codes of every language file in plugins/FireOptimizer/lang. */
   public List<String> availableLanguages() {
      File[] files = this.langFolder.listFiles((dir, name) -> name.endsWith(".yml"));
      List<String> codes = new java.util.ArrayList<>();
      codes.add(DEFAULT_LANGUAGE);
      if (files != null) {
         for (File f : files) {
            String code = f.getName().substring(0, f.getName().length() - 4).toLowerCase(Locale.ROOT);
            if (LANGUAGE_CODE.matcher(code).matches() && !codes.contains(code)) {
               codes.add(code);
            }
         }
      }

      java.util.Collections.sort(codes);
      return codes;
   }

   private String configuredLanguage() {
      File configFile = new File(this.plugin.getDataFolder(), "config.yml");
      String code = configFile.isFile() ? YamlConfiguration.loadConfiguration(configFile).getString("general.language", DEFAULT_LANGUAGE) : DEFAULT_LANGUAGE;
      code = code == null ? DEFAULT_LANGUAGE : code.trim().toLowerCase(Locale.ROOT).replace('-', '_');
      return LANGUAGE_CODE.matcher(code).matches() ? code : DEFAULT_LANGUAGE;
   }

   public void reload() {
      if (!this.langFolder.isDirectory() && !this.langFolder.mkdirs()) {
         this.plugin.getLogger().warning("Could not create the lang folder.");
      }

      this.migrateOldFileName();
      YamlConfiguration base = this.load(DEFAULT_LANGUAGE);
      if (base == null) {
         throw new IllegalStateException("Could not load lang/" + DEFAULT_LANGUAGE + ".yml.");
      }

      String wanted = this.configuredLanguage();
      YamlConfiguration chosen = base;
      this.language = DEFAULT_LANGUAGE;
      if (!wanted.equals(DEFAULT_LANGUAGE)) {
         YamlConfiguration other = this.load(wanted);
         if (other == null) {
            this.plugin.getLogger().warning("Language '" + wanted + "' was not found in the lang folder; using " + DEFAULT_LANGUAGE + ".");
         } else {
            // Entries missing from the chosen language fall back to English, in memory only.
            other.addDefaults(base);
            chosen = other;
            this.language = wanted;
         }
      }

      this.bundledDefaults = base;
      this.messages = chosen;
   }

   /** Loads lang/<code>.yml, creating it from the bundled copy when there is one and topping it up with new entries. */
   private YamlConfiguration load(String code) {
      String name = code + ".yml";
      File file = new File(this.langFolder, name);
      String resourcePath = "lang/" + name;
      boolean bundled = this.plugin.getResource(resourcePath) != null;
      if (!file.exists()) {
         if (!bundled) {
            return null;
         }

         this.plugin.saveResource(resourcePath, false);
      }

      try {
         YamlConfiguration loaded = new YamlConfiguration();
         loaded.options().parseComments(true);
         loaded.load(file);
         if (bundled) {
            YamlConfiguration defaults = new YamlConfiguration();
            defaults.options().parseComments(true);
            try (InputStream resource = this.plugin.getResource(resourcePath); InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
               defaults.load(reader);
            }

            Set<String> existing = new HashSet<>(loaded.getKeys(true));
            loaded.addDefaults(defaults);
            loaded.options().copyDefaults(true);
            for (String path : defaults.getKeys(true)) {
               if (!existing.contains(path) && !loaded.getComments(path).equals(defaults.getComments(path))) {
                  loaded.setComments(path, defaults.getComments(path));
               }
            }

            loaded.save(file);
         }

         return loaded;
      } catch (IOException | InvalidConfigurationException exception) {
         this.plugin.getLogger().log(Level.SEVERE, "Could not load " + resourcePath + ".", exception);
         return null;
      }
   }

   /** Older builds kept the English text in messages.yml (or message.yml); move it to lang/en_us.yml once so edits survive. */
   private void migrateOldFileName() {
      File target = new File(this.langFolder, DEFAULT_LANGUAGE + ".yml");
      for (String oldName : new String[]{"messages.yml", "message.yml"}) {
         File old = new File(this.plugin.getDataFolder(), oldName);
         if (old.isFile() && !target.exists()) {
            try {
               Files.move(old.toPath(), target.toPath());
               this.plugin.getLogger().info("Moved " + oldName + " to lang/" + DEFAULT_LANGUAGE + ".yml.");
            } catch (IOException exception) {
               this.plugin.getLogger().log(Level.WARNING, "Could not move " + oldName + " to lang/; using defaults.", exception);
            }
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

   private static final Pattern LEGACY_OR_HEX = Pattern.compile("&#([0-9A-Fa-f]{6})|&([0-9a-fk-orA-FK-OR])");
   private static final MiniMessage MINI = MiniMessage.miniMessage();

   /** Messages are MiniMessage. Old &a / &#RRGGBB codes from an edited messages.yml are converted first. */
   Component deserializeColors(String text) {
      return MINI.deserialize(legacyToMini(text), this.themeResolver());
   }

   private static String legacyToMini(String text) {
      if (text.indexOf('&') < 0) {
         return text;
      }

      Matcher matcher = LEGACY_OR_HEX.matcher(text);
      StringBuilder out = new StringBuilder();
      boolean bold = false;
      while (matcher.find()) {
         String close = bold ? "</bold>" : "";
         String tag;
         if (matcher.group(1) != null) {
            tag = close + "<#" + matcher.group(1) + ">";
            bold = false;
         } else {
            char code = Character.toLowerCase(matcher.group(2).charAt(0));
            switch (code) {
               case 'l' -> { tag = "<bold>"; bold = true; }
               case 'r' -> { tag = close + "<reset>"; bold = false; }
               case 'k', 'm', 'n', 'o' -> tag = "";
               default -> {
                  tag = close + "<" + switch (code) {
                     case '7' -> "muted";
                     case '8', '0' -> "dim";
                     case 'f' -> "value";
                     case 'a', '2' -> "success";
                     case 'c', '4' -> "critical";
                     case 'e', '6' -> "warning";
                     case 'd', '5' -> "accent";
                     default -> "info";
                  } + ">";
                  bold = false;
               }
            }
         }

         matcher.appendReplacement(out, Matcher.quoteReplacement(tag));
      }

      matcher.appendTail(out);
      return out.toString();
   }

   /** Every entry of the "colors" section becomes a tag: <accent>, <info>, <success>, <muted>... */
   private TagResolver themeResolver() {
      // Built-in palette first, so a tag still renders when the language file lacks or breaks an entry.
      java.util.Map<String, String> palette = new java.util.LinkedHashMap<>(java.util.Map.of(
         "muted", "#8A8F98", "info", "#55B5FF", "success", "#6CFF6C", "critical", "#FF5555",
         "warning", "#FFD54A", "value", "#FFFFFF", "accent", "#55B5FF", "dim", "#5C6068"));
      var section = this.messages.getConfigurationSection("colors");
      if (section != null) {
         for (String key : section.getKeys(false)) {
            String hex = String.valueOf(section.get(key)).trim();
            if (HEX_VALUE.matcher(hex).matches() && key.matches("[a-z0-9_-]+")) {
               palette.put(key, hex);
            }
         }
      }

      TagResolver.Builder builder = TagResolver.builder();
      palette.forEach((key, hex) -> builder.resolver(Placeholder.styling(key, TextColor.fromHexString(hex))));
      return builder.build();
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
