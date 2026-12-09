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

package dev.firesmasher.fireoptimizer.storage;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

public final class DataManager {
   public static final String[] FILES = new String[]{"config.yml", "discord.yml"};
   private static final List<String> LEGACY_FILES = List.of(
      "settings.yml", "optimization.yml", "lag-detection.yml", "performance.yml", "entities.yml", "chunks.yml", "redstone.yml"
   );
   private static final Map<String, String> LEGACY_SECTIONS = Map.of(
      "settings.yml",
      "performance",
      "optimization.yml",
      "auto-optimization",
      "lag-detection.yml",
      "lag-detection",
      "performance.yml",
      "performance",
      "entities.yml",
      "entity-optimizer",
      "chunks.yml",
      "chunk-optimizer",
      "redstone.yml",
      "redstone"
   );
   private final FireOptimizer plugin;
   private final Map<String, FileConfiguration> configurations = new LinkedHashMap<>();

   public DataManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void createDefaults() {
      if (!this.plugin.getDataFolder().exists() && !this.plugin.getDataFolder().mkdirs()) {
         throw new IllegalStateException("Could not create plugin data folder: " + this.plugin.getDataFolder());
      }

      for (String file : FILES) {
         File target = new File(this.plugin.getDataFolder(), file);
         File parent = target.getParentFile();
         if (!parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create configuration directory: " + parent);
         }

         if (!target.exists()) {
            this.plugin.saveResource(file, false);
         }
      }
   }

   public void loadAll() {
      File file = new File(this.plugin.getDataFolder(), "config.yml");

      try {
         this.removeLegacyRecordFiles();
         YamlConfiguration configuration = new YamlConfiguration();
         configuration.options().parseComments(true);
         configuration.load(file);
         removePersistedRecords(configuration);
         configuration.save(file);
         InputStream resource = this.plugin.getResource("config.yml");
         if (resource == null) {
            throw new IllegalStateException("Bundled config.yml is missing from the plugin JAR.");
         }

         YamlConfiguration parsedDefaults = new YamlConfiguration();
         parsedDefaults.options().parseComments(true);
         InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8);

         try {
            parsedDefaults.load(reader);
         } catch (Throwable var15) {
            try {
               reader.close();
            } catch (Throwable var14) {
               var15.addSuppressed(var14);
            }

            throw var15;
         }

         reader.close();
         YamlConfiguration defaults = parsedDefaults;
         boolean legacyConfigMigration = !configuration.getBoolean("general.legacy-config-migrated", false);
         boolean featureSettingsMigration = !configuration.getBoolean("general.feature-settings-migrated", false);
         boolean brandingMigration = hasLegacyBranding(configuration);
         Set<String> existingConfigPaths = new HashSet<>(configuration.getKeys(true));
         Set<String> existingCommentPaths = existingCommentPaths(configuration);
         if (legacyConfigMigration || featureSettingsMigration || brandingMigration) {
            List<File> filesToBackup = new ArrayList<>();
            filesToBackup.add(file);
            if (legacyConfigMigration) {
               for (String legacyName : LEGACY_FILES) {
                  filesToBackup.add(new File(file.getParentFile(), legacyName));
               }
            }

            backupExistingFiles(file.getParentFile(), filesToBackup);
         }

         if (legacyConfigMigration) {
            this.migrateLegacyConfigurations(configuration);
            configuration.set("general.legacy-config-migrated", true);
         }

         if (featureSettingsMigration) {
            this.migrateExistingFeatureSettings(configuration);
            configuration.set("general.feature-settings-migrated", true);
         }

         this.migrateDefaultBranding(configuration);
         this.migrateFreezeSettings(configuration);
         this.migrateRelocatedKeys(configuration, existingConfigPaths);
         String before = configuration.saveToString();
         List<String> healed = new ArrayList<>();
         healed.addAll(ConfigHealer.move(configuration, new String[][]{{"notifications.chat-alerts", "notifications.types.message-op"}}));
         healed.addAll(ConfigHealer.prune(configuration, defaults, "notifications", new String[0]));
         healed.addAll(ConfigHealer.repairTypes(configuration, defaults, "notifications", new String[0]));
         if (!healed.isEmpty() && !before.equals(configuration.saveToString())) {
            backupExistingFiles(file.getParentFile(), List.of(file));
            this.logHealing("config.yml", healed);
         }

         existingConfigPaths = new HashSet<>(configuration.getKeys(true));
         configuration.addDefaults(defaults);
         configuration.options().copyDefaults(true);
         copyDefaultValuesAndComments(configuration, defaults, existingConfigPaths, existingCommentPaths);
         configuration.save(file);
         this.configurations.clear();
         this.configurations.put("config.yml", configuration);
         this.migrateDataFiles(configuration.getString("rollback.history-file", "removal-history.dat"));
         this.loadDiscordConfiguration();
      } catch (IOException | InvalidConfigurationException exception) {
         this.plugin.getLogger().log(Level.SEVERE, "Could not load plugin configuration files.", exception);
         throw new IllegalStateException("Could not load plugin configuration files.", exception);
      }
   }

   private void loadDiscordConfiguration() throws IOException, InvalidConfigurationException {
      File file = new File(this.plugin.getDataFolder(), "discord.yml");
      if (!file.exists()) {
         this.plugin.saveResource("discord.yml", false);
      }

      YamlConfiguration configuration = new YamlConfiguration();
      configuration.options().parseComments(true);
      configuration.load(file);
      InputStream resource = this.plugin.getResource("discord.yml");
      if (resource == null) {
         throw new IllegalStateException("Bundled discord.yml is missing from the plugin JAR.");
      }

      YamlConfiguration defaults = new YamlConfiguration();
      defaults.options().parseComments(true);

      try (InputStreamReader reader = new InputStreamReader(resource, StandardCharsets.UTF_8)) {
         defaults.load(reader);
      }

      String[] dynamicRoots = new String[]{"webhooks", "bots"};
      String before = configuration.saveToString();
      List<String> healed = new ArrayList<>();
      this.migrateLegacyDiscord(configuration, healed);
      healed.addAll(ConfigHealer.prune(configuration, defaults, "", dynamicRoots));
      healed.addAll(ConfigHealer.repairTypes(configuration, defaults, "", dynamicRoots));
      if (!healed.isEmpty() && !before.equals(configuration.saveToString())) {
         backupExistingFiles(file.getParentFile(), List.of(file));
         this.logHealing("discord.yml", healed);
      }

      HashSet var10 = new HashSet(configuration.getKeys(true));
      Set existingCommentPaths = existingCommentPaths(configuration);
      configuration.addDefaults(defaults);
      copyDefaultValuesAndComments(configuration, defaults, var10, existingCommentPaths);
      configuration.save(file);
      this.configurations.put("discord.yml", configuration);
   }

   /** Folder for runtime data (frozen machines, removal history): plugins/FireOptimizer/data. */
   public Path dataDirectory() {
      Path directory = this.plugin.getDataFolder().toPath().resolve("data");

      try {
         Files.createDirectories(directory);
      } catch (IOException exception) {
         this.plugin.getLogger().warning("Could not create the data folder: " + exception.getMessage());
      }

      return directory;
   }

   /** Data files used to live in the plugin folder; move them into data/ (never overwriting a file already there). */
   private void migrateDataFiles(String historyFile) {
      Path root = this.plugin.getDataFolder().toPath();
      Path data = this.dataDirectory();
      List<String> names = new ArrayList<>(List.of("frozen.yml", "removal-history.dat"));
      if (historyFile != null && !historyFile.isBlank()) {
         names.add(Path.of(historyFile).getFileName().toString());
      }

      try (java.util.stream.Stream<Path> stream = Files.list(root)) {
         stream.map(path -> path.getFileName().toString())
            .filter(name -> name.startsWith("frozen.yml.corrupt-") || name.equals("frozen.yml.tmp"))
            .forEach(names::add);
      } catch (IOException ignored) {
      }

      for (String name : names) {
         Path source = root.resolve(name);
         Path target = data.resolve(name);
         if (Files.isRegularFile(source) && !Files.exists(target)) {
            try {
               Files.move(source, target);
               this.plugin.getLogger().info("Moved " + name + " into data/.");
            } catch (IOException exception) {
               this.plugin.getLogger().warning("Could not move " + name + " into data/: " + exception.getMessage());
            }
         }
      }
   }

   /** Old format: top-level bot-token / channel-id (and per-bot channel-id) become bots.main / channel-ids. */
   private void migrateLegacyDiscord(YamlConfiguration configuration, List<String> notes) {
      String token = configuration.getString("bot-token", "").trim();
      String channel = configuration.getString("channel-id", "").trim();
      boolean legacy = configuration.contains("bot-token", true) || configuration.contains("channel-id", true);
      if (token.equalsIgnoreCase("YOUR_BOT_TOKEN")) {
         token = "";
      }

      if (channel.equalsIgnoreCase("YOUR_CHANNEL_ID")) {
         channel = "";
      }

      if (legacy && !configuration.contains("bots.main.token", true)) {
         configuration.set("bots.main.token", token);
         configuration.set("bots.main.channel-ids", channel.isEmpty() ? new ArrayList<String>() : List.of(channel));
         configuration.set("bots.main.enabled", !token.isEmpty() && !channel.isEmpty());
         if (!token.isEmpty() && !channel.isEmpty() && !configuration.contains("enabled", true)) {
            configuration.set("enabled", true);
         }
      }

      if (legacy) {
         notes.add("migrated bot-token/channel-id -> bots.main");
      }

      configuration.set("bot-token", null);
      configuration.set("channel-id", null);
      ConfigurationSection bots = configuration.getConfigurationSection("bots");
      if (bots != null) {
         for (String name : bots.getKeys(false)) {
            ConfigurationSection bot = bots.getConfigurationSection(name);
            if (bot != null && bot.contains("channel-id", true)) {
               String single = bot.getString("channel-id", "").trim();
               List<String> ids = new ArrayList<>(bot.getStringList("channel-ids"));
               if (!single.isEmpty() && !ids.contains(single)) {
                  ids.add(single);
               }

               bot.set("channel-ids", ids);
               bot.set("channel-id", null);
               notes.add("migrated bots." + name + ".channel-id -> channel-ids");
            }
         }
      }
   }

   private void logHealing(String file, List<String> notes) {
      this.plugin.getLogger().info("Healed " + file + " (backup saved in backups/): " + String.join("; ", notes));
   }

   private void removeLegacyRecordFiles() throws IOException {
      File detectorFolder = new File(this.plugin.getDataFolder(), "detector");
      Files.deleteIfExists(new File(detectorFolder, "records.yml").toPath());

      try {
         Files.deleteIfExists(detectorFolder.toPath());
      } catch (DirectoryNotEmptyException exception) {
         this.plugin.getLogger().warning("Left the legacy detector directory in place because it contains files other than records.yml.");
      }
   }

   static void removePersistedRecords(YamlConfiguration configuration) {
      configuration.set("records", null);
      configuration.set("detector.records", null);
      configuration.set("freeze.records", null);
      configuration.set("player-data", null);
   }

   public FileConfiguration get(String name) {
      FileConfiguration cached = this.configurations.get(name);
      if (cached != null) {
         return cached;
      }

      FileConfiguration root = this.configurations.get("config.yml");
      if (root == null) {
         throw new IllegalArgumentException("Unknown or unloaded configuration file: " + name);
      }

      if ("config.yml".equals(name)) {
         return root;
      }

      String sectionName = LEGACY_SECTIONS.get(name);
      if (sectionName == null) {
         throw new IllegalArgumentException("Unknown configuration view: " + name);
      }

      ConfigurationSection section = root.getConfigurationSection(sectionName);
      if (section == null) {
         throw new IllegalStateException("Required configuration section is missing: " + sectionName);
      }

      YamlConfiguration view = new YamlConfiguration();
      this.copySection(section, view, "");
      this.configurations.put(name, view);
      return view;
   }

   public void save(String name) throws IOException {
      if (!Arrays.asList(FILES).contains(name)) {
         throw new IllegalArgumentException("Unknown persistent configuration file: " + name);
      }

      this.get(name).save(new File(this.plugin.getDataFolder(), name));
   }

   public void clear() {
      this.configurations.clear();
   }

   static Set<String> existingCommentPaths(YamlConfiguration configuration) {
      Set<String> paths = new HashSet<>();

      for (String path : configuration.getKeys(true)) {
         if (!configuration.getComments(path).isEmpty() || !configuration.getInlineComments(path).isEmpty()) {
            paths.add(path);
         }
      }

      return paths;
   }

   static void copyDefaultValuesAndComments(
      YamlConfiguration configuration, YamlConfiguration defaults, Set<String> existingConfigPaths, Set<String> existingCommentPaths
   ) {
      for (String path : defaults.getKeys(true)) {
         Object defaultValue = defaults.get(path);
         if (!(defaultValue instanceof ConfigurationSection) && !existingConfigPaths.contains(path)) {
            configuration.set(path, defaultValue);
         }

         if (!existingCommentPaths.contains(path)) {
            List<String> comments = new ArrayList<>(defaults.getComments(path));
            comments.addAll(defaults.getInlineComments(path));
            if (!comments.isEmpty()) {
               configuration.setComments(path, comments);
            }
         }
      }
   }

   private static boolean hasLegacyBranding(YamlConfiguration configuration) {
      return "&#318EF2&lKZOPTIMIZATION".equals(configuration.getString("gui.title"))
         || "<#318EF2><bold>KZOPTIMIZATION</bold></#318EF2> <dark_gray>»</dark_gray> <white>".equals(configuration.getString("general.prefix"))
         || "<#318EF2><bold>KZOPTIMIZATION</bold></#318EF2> <dark_gray>»</dark_gray> <white>".equals(configuration.getString("notifications.prefix"));
   }

   private static void backupExistingFiles(File dataFolder, List<File> files) throws IOException {
      if (!files.isEmpty()) {
         File backupRoot = new File(dataFolder, "backups/migration-" + System.currentTimeMillis());

         for (File file : files) {
            if (file.isFile()) {
               Path relativePath = dataFolder.toPath().relativize(file.toPath());
               File backup = backupRoot.toPath().resolve(relativePath).toFile();
               File parent = backup.getParentFile();
               if (!parent.exists() && !parent.mkdirs()) {
                  throw new IOException("Could not create migration backup directory: " + parent);
               }

               Files.copy(file.toPath(), backup.toPath(), StandardCopyOption.COPY_ATTRIBUTES);
            }
         }
      }
   }

   private void copySection(ConfigurationSection source, YamlConfiguration destination, String prefix) {
      for (String key : source.getKeys(false)) {
         String path = prefix.isEmpty() ? key : prefix + "." + key;
         Object value = source.get(key);
         if (value instanceof ConfigurationSection child) {
            this.copySection(child, destination, path);
         } else {
            destination.set(path, value);
         }
      }
   }

   private void migrateLegacyConfigurations(YamlConfiguration destination) throws IOException, InvalidConfigurationException {
      File legacyRoot = this.plugin.getDataFolder();
      this.migrateFile(
         destination,
         new File(legacyRoot, "settings.yml"),
         Map.of(
            "auto-mode.enabled",
            "auto-optimization.enabled",
            "monitor.interval-seconds",
            "performance.interval-seconds",
            "alerts.enabled",
            "notifications.enabled"
         )
      );
      this.migrateTree(destination, new File(legacyRoot, "optimization.yml"), "", "auto-optimization");
      this.migrateTree(destination, new File(legacyRoot, "lag-detection.yml"), "", "lag-detection");
      this.migrateTree(destination, new File(legacyRoot, "performance.yml"), "", "performance");
      this.migrateFile(destination, new File(legacyRoot, "performance.yml"), Map.of("memory.warning-percent", "memory.warning-percent"));
      this.migrateTree(destination, new File(legacyRoot, "entities.yml"), "", "entity-optimizer");
      this.migrateTree(destination, new File(legacyRoot, "chunks.yml"), "", "chunk-optimizer");
      this.migrateTree(destination, new File(legacyRoot, "redstone.yml"), "", "redstone");
      this.migrateFile(destination, new File(legacyRoot, "config.yml"), Map.of("logging.startup-summary", "general.startup-summary"));
   }

   private void migrateExistingFeatureSettings(YamlConfiguration configuration) {
      this.copyIfMissing(configuration, "entity-optimizer.protection.enabled", "entity-governor.enabled");
      this.copyIfMissing(configuration, "entity-optimizer.protection.max-natural-mobs-per-world", "entity-governor.limits.mobs-per-world");
      this.copyIfMissing(configuration, "chunk-optimizer.monitoring.enabled", "chunk-governor.enabled");
      ConfigurationSection oldWorldLimits = configuration.getConfigurationSection("entity-optimizer.per-world");
      if (oldWorldLimits != null) {
         for (String world : oldWorldLimits.getKeys(false)) {
            String oldPath = "entity-optimizer.per-world." + world + ".max-natural-mobs";
            String newPath = "entity-governor.world-limits." + world + ".mobs";
            this.copyIfMissing(configuration, oldPath, newPath);
         }
      }
   }

   private void migrateFreezeSettings(YamlConfiguration configuration) {
      this.copyIfMissing(configuration, "lag-machine-removal.enabled", "freeze.enabled");
      this.copyIfMissing(configuration, "lag-machine-removal.automatic", "freeze.auto-freeze");
      this.copyIfMissing(configuration, "lag-machine-removal.analysis-radius", "freeze.analysis-radius");
      this.copyIfMissing(configuration, "lag-machine-removal.max-analysis-blocks", "freeze.max-analysis-blocks");
      this.copyIfMissing(configuration, "lag-machine-removal.max-analysis-candidates-per-scan", "freeze.max-analysis-candidates-per-scan");
      this.copyIfMissing(configuration, "lag-machine-removal.minimum-component-blocks", "freeze.minimum-component-blocks");
      this.copyIfMissing(configuration, "lag-machine-removal.minimum-confirmation-scans", "freeze.minimum-confirmation-scans");
      this.copyIfMissing(configuration, "lag-machine-removal.minimum-events-over-threshold", "freeze.minimum-events-over-threshold");
      this.copyIfMissing(configuration, "lag-machine-removal.confirmation-cooldown-seconds", "freeze.confirmation-cooldown-seconds");
      this.copyIfMissing(configuration, "freeze.minimum-events-over-threshold", "lag-detection.farm-protection.minimum-activity-multiplier");
      this.copyIfMissing(configuration, "freeze.minimum-component-blocks", "lag-detection.farm-protection.minimum-component-blocks");
   }

   private void migrateDefaultBranding(YamlConfiguration configuration) {
      String oldPrefix = "<#318EF2><bold>KZOPTIMIZATION</bold></#318EF2> <dark_gray>»</dark_gray> <white>";
      String newPrefix = "&#55B5FF&lFIREOPTIMIZER &8» &f";

      for (String path : new String[]{"general.prefix", "notifications.prefix"}) {
         if (oldPrefix.equals(configuration.getString(path))) {
            configuration.set(path, newPrefix);
         }
      }

      if ("&#318EF2&lKZOPTIMIZATION".equals(configuration.getString("gui.title"))) {
         configuration.set("gui.title", "&#55B5FF&lFIREOPTIMIZER");
      }
   }

   /**
    * Some keys used to sit in sections the plugin never read, so editing them did nothing.
    * They now live where the code reads them; values already set by the server owner are carried over.
    */
   private void migrateRelocatedKeys(YamlConfiguration configuration, Set<String> existingConfigPaths) {
      String[][] moves = {
         {"chunks.max-loads-per-window", "lag-detection.chunks.max-loads-per-window"},
         {"items.max-spawns-per-window", "lag-detection.items.max-spawns-per-window"},
         {"hopper-protection.enabled", "redstone.hopper-protection.enabled"},
         {"redstone.max-updates-per-window", "lag-detection.redstone.max-updates-per-window"}
      };

      for (String[] move : moves) {
         if (configuration.contains(move[0]) && !configuration.contains(move[1])) {
            configuration.set(move[1], configuration.get(move[0]));
            existingConfigPaths.add(move[1]);
         }
      }

      configuration.set("chunks", null);
      configuration.set("items", null);
      configuration.set("hopper-protection", null);
      configuration.set("redstone.max-updates-per-window", null);
   }

   private void copyIfMissing(YamlConfiguration configuration, String source, String target) {
      if (configuration.contains(source) && !configuration.contains(target)) {
         configuration.set(target, configuration.get(source));
      }
   }

   private void migrateFile(YamlConfiguration destination, File file, Map<String, String> paths) throws IOException, InvalidConfigurationException {
      if (file.isFile()) {
         YamlConfiguration legacy = new YamlConfiguration();
         legacy.load(file);
         paths.forEach((source, target) -> {
            if (legacy.contains(source) && !destination.contains(target)) {
               destination.set(target, legacy.get(source));
            }
         });
      }
   }

   private void migrateTree(YamlConfiguration destination, File file, String sourcePrefix, String destinationPrefix) throws IOException, InvalidConfigurationException {
      if (file.isFile()) {
         YamlConfiguration legacy = new YamlConfiguration();
         legacy.load(file);
         ConfigurationSection source = (ConfigurationSection)(sourcePrefix.isEmpty() ? legacy : legacy.getConfigurationSection(sourcePrefix));
         if (source != null) {
            this.migrateSection(destination, source, destinationPrefix);
         }
      }
   }

   private void migrateSection(YamlConfiguration destination, ConfigurationSection source, String destinationPrefix) {
      for (String key : source.getKeys(false)) {
         String target = destinationPrefix + "." + key;
         Object value = source.get(key);
         if (value instanceof ConfigurationSection child) {
            this.migrateSection(destination, child, target);
         } else if (!destination.contains(target)) {
            destination.set(target, value);
         }
      }
   }
}
