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

import dev.firesmasher.fireoptimizer.util.Sched;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDA.Status;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.OnlineStatus;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Activity;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

public final class DiscordBotManager {
   private static final Pattern WEBHOOK_URL = Pattern.compile(
      "^https://(?:(?:canary|ptb)\\.)?(?:discord|discordapp)\\.com/api/(?:v\\d+/)?webhooks/\\d+/[\\w-]+(?:\\?.*)?$"
   );
   private static final Pattern SNOWFLAKE = Pattern.compile("\\d{16,22}");
   private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
   private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneId.systemDefault());

   private final FireOptimizer plugin;
   private final Map<String, Long> detectionCooldowns = new LinkedHashMap<>();
   private final AtomicLong generation = new AtomicLong();
   private final Object lifecycleLock = new Object();
   private final Map<String, JDA> bots = new ConcurrentHashMap<>();
   private volatile HttpClient http;

   private record Field(String name, String value, boolean inline) {
   }

   private record Embed(
      String title, String description, String url, int color, boolean timestamp, String authorName, String authorIcon, String authorUrl,
      String thumbnail, String image, String footer, String footerIcon, List<Field> fields
   ) {
   }

   private record Msg(String content, Embed embed, boolean everyone, List<String> roles, List<String> users) {
      boolean empty() {
         return this.content.isBlank() && this.embed == null;
      }
   }

   public DiscordBotManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void start() {
      long startGeneration = this.generation.incrementAndGet();
      FileConfiguration settings = this.settings();
      if (!settings.getBoolean("enabled", false)) {
         return;
      }

      this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
      int webhookCount = 0;
      ConfigurationSection webhooks = settings.getConfigurationSection("webhooks");
      if (webhooks != null) {
         for (String name : webhooks.getKeys(false)) {
            ConfigurationSection section = webhooks.getConfigurationSection(name);
            if (section != null && section.getBoolean("enabled", false)) {
               if (WEBHOOK_URL.matcher(section.getString("url", "").trim()).matches()) {
                  webhookCount++;
               } else {
                  this.plugin.getLogger().warning("Discord webhook '" + name + "' is enabled but its url is missing or not a Discord webhook URL.");
               }
            }
         }
      }

      int botCount = 0;
      ConfigurationSection botSection = settings.getConfigurationSection("bots");
      if (botSection != null) {
         for (String name : botSection.getKeys(false)) {
            ConfigurationSection section = botSection.getConfigurationSection(name);
            if (section != null && section.getBoolean("enabled", false) && this.startBot(name, section, startGeneration)) {
               botCount++;
            }
         }
      }

      if (botCount == 0 && webhookCount == 0) {
         this.plugin.getLogger().warning("Discord alerts are enabled but no bot or webhook in discord.yml is enabled and valid.");
      } else {
         this.plugin.getLogger().info("Discord alerts: " + webhookCount + " webhook(s), " + botCount + " bot(s).");
      }
   }

   private boolean startBot(String name, ConfigurationSection section, long startGeneration) {
      String token = section.getString("token", "").trim();
      List<String> channels = new ArrayList<>();
      for (String id : section.getStringList("channel-ids")) {
         if (SNOWFLAKE.matcher(id.trim()).matches()) {
            channels.add(id.trim());
         } else if (!id.isBlank()) {
            this.plugin.getLogger().warning("Discord bot '" + name + "': '" + id + "' is not a numeric channel ID.");
         }
      }

      String single = section.getString("channel-id", "").trim();
      if (SNOWFLAKE.matcher(single).matches() && !channels.contains(single)) {
         channels.add(single);
      }

      if (token.isEmpty() || "YOUR_BOT_TOKEN".equalsIgnoreCase(token) || channels.isEmpty()) {
         this.plugin.getLogger().warning("Discord bot '" + name + "' is enabled but needs a token and at least one channel ID.");
         return false;
      }

      OnlineStatus status;
      try {
         status = OnlineStatus.valueOf(section.getString("status", "ONLINE").trim().toUpperCase());
      } catch (IllegalArgumentException exception) {
         status = OnlineStatus.ONLINE;
      }

      String activityText = section.getString("activity.text", "").trim();
      String activityType = section.getString("activity.type", "WATCHING").trim().toUpperCase();
      OnlineStatus finalStatus = status;
      Sched.async(this.plugin, () -> {
         JDA connection = null;

         try {
            JDABuilder builder = JDABuilder.createDefault(token).setStatus(finalStatus);
            if (!activityText.isEmpty()) {
               builder.setActivity(switch (activityType) {
                  case "PLAYING" -> Activity.playing(activityText);
                  case "LISTENING" -> Activity.listening(activityText);
                  case "COMPETING" -> Activity.competing(activityText);
                  default -> Activity.watching(activityText);
               });
            }

            connection = builder.addEventListeners(new Object[]{new ListenerAdapter() {
               public void onReady(ReadyEvent event) {
                  DiscordBotManager.this.checkPermissions(name, event.getJDA(), channels, startGeneration);
               }
            }}).build();
            synchronized (this.lifecycleLock) {
               if (this.generation.get() != startGeneration) {
                  connection.shutdownNow();
                  return;
               }

               this.bots.put(name, connection);
            }

            connection.awaitStatus(Status.CONNECTED, new Status[]{Status.FAILED_TO_LOGIN, Status.SHUTDOWN});
            if (connection.getStatus() != Status.CONNECTED) {
               this.botFailed(name, connection, startGeneration);
            }
         } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            this.botFailed(name, connection, startGeneration);
         } catch (RuntimeException exception) {
            this.botFailed(name, connection, startGeneration);
         }
      });
      return true;
   }

   private void checkPermissions(String name, JDA connection, List<String> channels, long startGeneration) {
      for (String id : channels) {
         TextChannel channel = connection.getTextChannelById(id);
         if (channel == null) {
            this.plugin.getLogger().warning("Discord bot '" + name + "' cannot see channel " + id + "; check the ID and bot access.");
         } else {
            channel.getGuild().retrieveMemberById(connection.getSelfUser().getId()).queue(member -> {
               if (this.generation.get() == startGeneration) {
                  if (!member.hasPermission(channel, new Permission[]{Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND, Permission.MESSAGE_EMBED_LINKS})) {
                     this.plugin.getLogger().warning("Discord bot '" + name + "' lacks View Channel, Send Messages or Embed Links in #" + channel.getName() + ".");
                  } else {
                     this.plugin.getLogger().info("Discord bot '" + name + "' ready in #" + channel.getName() + ".");
                  }
               }
            }, failure -> this.plugin.getLogger().warning("Could not verify Discord bot '" + name + "' permissions in channel " + id + "."));
         }
      }
   }

   private void botFailed(String name, JDA connection, long startGeneration) {
      synchronized (this.lifecycleLock) {
         if (connection != null) {
            this.bots.remove(name, connection);
         }

         if (this.generation.get() == startGeneration) {
            this.plugin.getLogger().warning("Discord bot '" + name + "' failed to connect or authenticate. Check its token in discord.yml.");
         }
      }

      if (connection != null) {
         connection.shutdownNow();
      }
   }

   public void shutdown() {
      List<JDA> connections;
      synchronized (this.lifecycleLock) {
         this.generation.incrementAndGet();
         connections = new ArrayList<>(this.bots.values());
         this.bots.clear();
      }

      for (JDA connection : connections) {
         connection.shutdownNow();
      }

      synchronized (this) {
         this.detectionCooldowns.clear();
      }
   }

   public void detection(Location location, String reason, String machineId, String playerName, boolean frozen) {
      FileConfiguration settings = this.settings();
      if (location == null || location.getWorld() == null || !settings.getBoolean("enabled", false)) {
         return;
      }

      if (!this.recordDetection(machineId, location)) {
         return;
      }

      MessageManager messages = this.plugin.getMessageManager();
      String world = location.getWorld().getName();
      Instant now = Instant.now();
      Map<String, String> placeholders = new LinkedHashMap<>();
      placeholders.put("player", safe(playerName, "Unknown"));
      placeholders.put("world", world);
      placeholders.put("x", String.valueOf(location.getBlockX()));
      placeholders.put("y", String.valueOf(location.getBlockY()));
      placeholders.put("z", String.valueOf(location.getBlockZ()));
      placeholders.put("location", location.getBlockX() + ", " + location.getBlockY() + ", " + location.getBlockZ());
      placeholders.put("reason", safe(reason, "No reason provided"));
      placeholders.put("id", machineId == null ? "unknown" : machineId);
      placeholders.put("status", frozen ? "frozen" : "not frozen");
      placeholders.put("frozen", messages.text(frozen ? "discord.freeze-yes" : "discord.freeze-no"));
      placeholders.put("server", this.plugin.getServer().getName());
      placeholders.put("time", TIME.format(now));
      placeholders.put("date", DATE.format(now));

      ConfigurationSection webhooks = settings.getConfigurationSection("webhooks");
      if (webhooks != null) {
         for (String name : webhooks.getKeys(false)) {
            ConfigurationSection section = webhooks.getConfigurationSection(name);
            if (section == null || !section.getBoolean("enabled", false) || !this.accepts(section, world, frozen)) {
               continue;
            }

            String url = section.getString("url", "").trim();
            if (!WEBHOOK_URL.matcher(url).matches()) {
               continue;
            }

            Msg msg = this.build(settings, section, placeholders, frozen);
            if (msg.empty()) {
               continue;
            }

            String threadId = section.getString("thread-id", "").trim();
            if (SNOWFLAKE.matcher(threadId).matches()) {
               url = url + (url.contains("?") ? "&" : "?") + "thread_id=" + threadId;
            }

            String json = this.webhookJson(msg, apply(section.getString("username", ""), placeholders), section.getString("avatar-url", "").trim());
            this.post(name, url, json, 0);
         }
      }

      ConfigurationSection botSection = settings.getConfigurationSection("bots");
      if (botSection != null) {
         for (String name : botSection.getKeys(false)) {
            ConfigurationSection section = botSection.getConfigurationSection(name);
            if (section != null && section.getBoolean("enabled", false) && this.accepts(section, world, frozen)) {
               this.sendBot(name, settings, section, placeholders, frozen);
            }
         }
      }
   }

   private boolean accepts(ConfigurationSection target, String world, boolean frozen) {
      if (target.getBoolean("only-frozen", false) && !frozen) {
         return false;
      }

      List<String> worlds = target.getStringList("worlds");
      return worlds.isEmpty() || worlds.stream().anyMatch(w -> w.equalsIgnoreCase(world));
   }

   private void sendBot(String name, FileConfiguration settings, ConfigurationSection section, Map<String, String> placeholders, boolean frozen) {
      JDA connection = this.bots.get(name);
      if (connection == null || connection.getStatus() != Status.CONNECTED) {
         this.plugin.getLogger().warning("A Discord alert could not be sent because bot '" + name + "' is not connected.");
         return;
      }

      Msg msg = this.build(settings, section, placeholders, frozen);
      if (msg.empty()) {
         return;
      }

      MessageCreateBuilder builder = new MessageCreateBuilder();
      String content = this.contentWithMentions(msg);
      if (!content.isBlank()) {
         builder.setContent(content);
      }

      if (msg.embed() != null) {
         builder.setEmbeds(this.embed(msg.embed()).build());
      }

      Set<Message.MentionType> allowed = msg.everyone()
         ? EnumSet.of(Message.MentionType.EVERYONE, Message.MentionType.HERE)
         : EnumSet.noneOf(Message.MentionType.class);
      builder.setAllowedMentions(allowed);
      builder.mentionRoles(msg.roles());
      builder.mentionUsers(msg.users());
      MessageCreateData data = builder.build();
      List<String> channels = new ArrayList<>(section.getStringList("channel-ids"));
      String single = section.getString("channel-id", "").trim();
      if (!single.isEmpty() && !channels.contains(single)) {
         channels.add(single);
      }

      for (String id : channels) {
         TextChannel channel = SNOWFLAKE.matcher(id.trim()).matches() ? connection.getTextChannelById(id.trim()) : null;
         if (channel == null) {
            this.plugin.getLogger().warning("Discord bot '" + name + "' could not find channel " + id + ".");
         } else {
            channel.sendMessage(data)
               .queue(
                  ignored -> {},
                  failure -> this.plugin.getLogger().warning("Discord rejected an alert from bot '" + name + "' in channel " + id + "; check its permissions.")
               );
         }
      }
   }

   private EmbedBuilder embed(Embed e) {
      EmbedBuilder builder = new EmbedBuilder().setColor(e.color());
      if (!e.title().isBlank()) {
         builder.setTitle(cut(e.title(), 256), e.url().isBlank() ? null : e.url());
      }

      if (!e.description().isBlank()) {
         builder.setDescription(cut(e.description(), 4096));
      }

      if (e.timestamp()) {
         builder.setTimestamp(Instant.now());
      }

      if (!e.authorName().isBlank()) {
         builder.setAuthor(cut(e.authorName(), 256), blankToNull(e.authorUrl()), blankToNull(e.authorIcon()));
      }

      if (!e.thumbnail().isBlank()) {
         builder.setThumbnail(e.thumbnail());
      }

      if (!e.image().isBlank()) {
         builder.setImage(e.image());
      }

      if (!e.footer().isBlank()) {
         builder.setFooter(cut(e.footer(), 2048), blankToNull(e.footerIcon()));
      }

      for (Field field : e.fields()) {
         builder.addField(field.name(), field.value(), field.inline());
      }

      return builder;
   }

   private Msg build(FileConfiguration root, ConfigurationSection target, Map<String, String> ph, boolean frozen) {
      String content = apply(this.str(root, target, "content", ""), ph);
      List<String> roles = this.ids(this.list(root, target, "mentions.roles"));
      List<String> users = this.ids(this.list(root, target, "mentions.users"));
      boolean everyone = this.bool(root, target, "mentions.everyone", false);
      Embed embed = null;
      if (this.bool(root, target, "embed.enabled", true)) {
         String colorKey = frozen ? "embed.frozen-color" : "embed.color";
         List<Field> fields = new ArrayList<>();
         for (Map<?, ?> raw : this.fieldMaps(root, target)) {
            String name = apply(String.valueOf(raw.get("name") == null ? "" : raw.get("name")), ph);
            String value = apply(String.valueOf(raw.get("value") == null ? "" : raw.get("value")), ph);
            if (!name.isBlank() && !value.isBlank() && fields.size() < 25) {
               fields.add(new Field(cut(name, 256), cut(value, 1024), "true".equalsIgnoreCase(String.valueOf(raw.get("inline")))));
            }
         }

         embed = new Embed(
            apply(this.str(root, target, "embed.title", ""), ph),
            apply(this.str(root, target, "embed.description", ""), ph),
            apply(this.str(root, target, "embed.url", ""), ph),
            parseColor(this.str(root, target, colorKey, this.str(root, target, "embed.color", "#FF4D48"))),
            this.bool(root, target, "embed.timestamp", true),
            apply(this.str(root, target, "embed.author.name", ""), ph),
            apply(this.str(root, target, "embed.author.icon-url", ""), ph),
            apply(this.str(root, target, "embed.author.url", ""), ph),
            apply(this.str(root, target, "embed.thumbnail-url", ""), ph),
            apply(this.str(root, target, "embed.image-url", ""), ph),
            apply(this.str(root, target, "embed.footer.text", ""), ph),
            apply(this.str(root, target, "embed.footer.icon-url", ""), ph),
            fields
         );
         if (embed.title().isBlank() && embed.description().isBlank() && embed.fields().isEmpty()) {
            embed = null;
         }
      }

      return new Msg(content, embed, everyone, roles, users);
   }

   private String str(FileConfiguration root, ConfigurationSection target, String path, String def) {
      String full = "message." + path;
      if (target != null && target.contains(full, true)) {
         return target.getString(full, def);
      }

      return root.getString(full, def);
   }

   private boolean bool(FileConfiguration root, ConfigurationSection target, String path, boolean def) {
      String full = "message." + path;
      if (target != null && target.contains(full, true)) {
         return target.getBoolean(full, def);
      }

      return root.getBoolean(full, def);
   }

   private List<String> list(FileConfiguration root, ConfigurationSection target, String path) {
      String full = "message." + path;
      if (target != null && target.contains(full, true)) {
         return target.getStringList(full);
      }

      return root.getStringList(full);
   }

   private List<? extends Map<?, ?>> fieldMaps(FileConfiguration root, ConfigurationSection target) {
      String full = "message.embed.fields";
      if (target != null && target.contains(full, true)) {
         return target.getMapList(full);
      }

      return root.getMapList(full);
   }

   private List<String> ids(List<String> values) {
      List<String> result = new ArrayList<>();
      for (String value : values) {
         if (SNOWFLAKE.matcher(value.trim()).matches()) {
            result.add(value.trim());
         }
      }

      return result;
   }

   private String contentWithMentions(Msg msg) {
      StringBuilder out = new StringBuilder();
      if (msg.everyone()) {
         out.append("@everyone ");
      }

      for (String role : msg.roles()) {
         out.append("<@&").append(role).append("> ");
      }

      for (String user : msg.users()) {
         out.append("<@").append(user).append("> ");
      }

      return cut(out + msg.content(), 2000).trim();
   }

   private String webhookJson(Msg msg, String username, String avatarUrl) {
      StringBuilder json = new StringBuilder("{");
      String content = this.contentWithMentions(msg);
      if (!content.isBlank()) {
         json.append("\"content\":").append(quote(content)).append(',');
      }

      if (!username.isBlank()) {
         json.append("\"username\":").append(quote(cut(username, 80))).append(',');
      }

      if (!avatarUrl.isBlank()) {
         json.append("\"avatar_url\":").append(quote(avatarUrl)).append(',');
      }

      if (msg.embed() != null) {
         Embed e = msg.embed();
         json.append("\"embeds\":[{\"color\":").append(e.color());
         if (!e.title().isBlank()) {
            json.append(",\"title\":").append(quote(cut(e.title(), 256)));
            if (!e.url().isBlank()) {
               json.append(",\"url\":").append(quote(e.url()));
            }
         }

         if (!e.description().isBlank()) {
            json.append(",\"description\":").append(quote(cut(e.description(), 4096)));
         }

         if (e.timestamp()) {
            json.append(",\"timestamp\":").append(quote(Instant.now().toString()));
         }

         if (!e.authorName().isBlank()) {
            json.append(",\"author\":{\"name\":").append(quote(cut(e.authorName(), 256)));
            if (!e.authorUrl().isBlank()) {
               json.append(",\"url\":").append(quote(e.authorUrl()));
            }

            if (!e.authorIcon().isBlank()) {
               json.append(",\"icon_url\":").append(quote(e.authorIcon()));
            }

            json.append('}');
         }

         if (!e.thumbnail().isBlank()) {
            json.append(",\"thumbnail\":{\"url\":").append(quote(e.thumbnail())).append('}');
         }

         if (!e.image().isBlank()) {
            json.append(",\"image\":{\"url\":").append(quote(e.image())).append('}');
         }

         if (!e.footer().isBlank()) {
            json.append(",\"footer\":{\"text\":").append(quote(cut(e.footer(), 2048)));
            if (!e.footerIcon().isBlank()) {
               json.append(",\"icon_url\":").append(quote(e.footerIcon()));
            }

            json.append('}');
         }

         if (!e.fields().isEmpty()) {
            json.append(",\"fields\":[");
            for (int i = 0; i < e.fields().size(); i++) {
               Field f = e.fields().get(i);
               json.append(i == 0 ? "" : ",")
                  .append("{\"name\":")
                  .append(quote(f.name()))
                  .append(",\"value\":")
                  .append(quote(f.value()))
                  .append(",\"inline\":")
                  .append(f.inline())
                  .append('}');
            }

            json.append(']');
         }

         json.append("}],");
      }

      json.append("\"allowed_mentions\":{\"parse\":").append(msg.everyone() ? "[\"everyone\"]" : "[]");
      json.append(",\"roles\":").append(jsonArray(msg.roles())).append(",\"users\":").append(jsonArray(msg.users())).append("}}");
      return json.toString();
   }

   private void post(String name, String url, String json, int attempt) {
      HttpClient client = this.http;
      if (client == null) {
         return;
      }

      HttpRequest request = HttpRequest.newBuilder(URI.create(url))
         .timeout(Duration.ofSeconds(10))
         .header("Content-Type", "application/json")
         .header("User-Agent", "FireOptimizer")
         .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
         .build();
      long gen = this.generation.get();
      client.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((response, error) -> {
         if (this.generation.get() != gen) {
            return;
         }

         if (error != null) {
            this.plugin.getLogger().warning("Discord webhook '" + name + "' request failed: " + error.getClass().getSimpleName());
         } else if (response.statusCode() == 429 && attempt < 2) {
            double seconds = 1.0;
            try {
               seconds = Double.parseDouble(response.headers().firstValue("Retry-After").orElse("1"));
            } catch (NumberFormatException ignored) {
            }

            long delay = (long)(Math.min(30.0, Math.max(0.1, seconds)) * 1000.0);
            CompletableFuture.runAsync(() -> this.post(name, url, json, attempt + 1), CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS));
         } else if (response.statusCode() >= 300) {
            this.plugin.getLogger().warning("Discord webhook '" + name + "' was rejected (HTTP " + response.statusCode() + "); check its URL and message settings.");
         }
      });
   }

   private FileConfiguration settings() {
      return this.plugin.getDataManager().get("discord.yml");
   }

   private synchronized boolean recordDetection(String machineId, Location location) {
      long now = System.currentTimeMillis();
      long cooldown = Math.max(1L, this.settings().getLong("detection-cooldown-seconds", 300L)) * 1000L;
      String key = machineId != null && !machineId.isBlank()
         ? machineId
         : location.getWorld().getUID() + ":" + location.getBlockX() + ":" + location.getBlockY() + ":" + location.getBlockZ();
      this.detectionCooldowns.entrySet().removeIf(entry -> now - entry.getValue() >= cooldown);
      Long previous = this.detectionCooldowns.get(key);
      if (previous != null && now - previous < cooldown) {
         return false;
      }

      if (this.detectionCooldowns.size() >= 10000) {
         this.detectionCooldowns.remove(this.detectionCooldowns.keySet().iterator().next());
      }

      this.detectionCooldowns.put(key, now);
      return true;
   }

   private static String apply(String text, Map<String, String> placeholders) {
      if (text == null || text.isEmpty()) {
         return "";
      }

      String result = text;
      for (Map.Entry<String, String> entry : placeholders.entrySet()) {
         result = result.replace("{" + entry.getKey() + "}", entry.getValue());
      }

      return result.trim();
   }

   private static int parseColor(String value) {
      String v = value == null ? "" : value.trim();
      try {
         if (v.startsWith("#")) {
            return Integer.parseInt(v.substring(1), 16) & 16777215;
         }

         if (v.toLowerCase().startsWith("0x")) {
            return Integer.parseInt(v.substring(2), 16) & 16777215;
         }

         return Integer.parseInt(v) & 16777215;
      } catch (NumberFormatException exception) {
         return 16726072;
      }
   }

   private static String blankToNull(String value) {
      return value == null || value.isBlank() ? null : value;
   }

   private static String cut(String value, int max) {
      return value.length() > max ? value.substring(0, max - 3) + "..." : value;
   }

   private static String jsonArray(List<String> values) {
      StringBuilder out = new StringBuilder("[");
      for (int i = 0; i < values.size(); i++) {
         out.append(i == 0 ? "" : ",").append(quote(values.get(i)));
      }

      return out.append(']').toString();
   }

   private static String quote(String value) {
      StringBuilder out = new StringBuilder("\"");
      for (int i = 0; i < value.length(); i++) {
         char c = value.charAt(i);
         switch (c) {
            case '"' -> out.append("\\\"");
            case '\\' -> out.append("\\\\");
            case '\n' -> out.append("\\n");
            case '\r' -> out.append("\\r");
            case '\t' -> out.append("\\t");
            default -> {
               if (c < ' ') {
                  out.append(String.format("\\u%04x", (int)c));
               } else {
                  out.append(c);
               }
            }
         }
      }

      return out.append('"').toString();
   }

   private static String safe(String value, String fallback) {
      return value != null && !value.isBlank() ? cut(value, 1024) : fallback;
   }
}
