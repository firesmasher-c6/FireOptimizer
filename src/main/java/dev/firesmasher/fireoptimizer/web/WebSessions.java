package dev.firesmasher.fireoptimizer.web;

import com.google.gson.*;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.util.Sched;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.GZIPOutputStream;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

/**
 * Live web access. The page address grants nothing: a console-granted player, online, approves each
 * browser in an in-game dialog by typing the code it shows. This server decides who is logged in
 * and only ever makes outgoing requests.
 */
public final class WebSessions {
   private static final class User {
      String hash, uuid, name, skin;
      long expiresAt;
   }

   private static final class Data {
      String id, agent;
      Map<String, String> grants = new ConcurrentHashMap<>(); // uuid -> role
      List<User> users = new CopyOnWriteArrayList<>();
   }

   private static final SecureRandom RANDOM = new SecureRandom();
   private static final Gson GSON = new Gson();
   private final FireOptimizer plugin;
   private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.ALWAYS).build();
   private final Map<UUID, Long> prompted = new ConcurrentHashMap<>();
   private final JsonArray results = new JsonArray();
   private Data data;
   private WorldMap map;
   private WebActions actions;
   private ConfigurationSection settings;
   private Sched.Handle timer;
   private long ticks, cursor, epoch;
   private volatile long nextAt;
   private volatile boolean inFlight, awake;

   public WebSessions(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private File file() {
      return new File(this.plugin.getDataFolder(), "web/server.json");
   }

   public void start() {
      YamlConfiguration yml = new YamlConfiguration();
      try (InputStream in = this.plugin.getResource("plugin.yml")) {
         yml.load(new InputStreamReader(in, StandardCharsets.UTF_8));
      } catch (Exception e) {
         this.plugin.getLogger().warning("Could not read the web settings: " + e);
      }
      this.settings = yml.getConfigurationSection("web");
      if (this.settings == null || !this.settings.getBoolean("enabled", true)) return;
      this.map = new WorldMap(this.plugin);
      this.actions = new WebActions(this.plugin);
      try {
         if (this.file().isFile()) this.data = GSON.fromJson(Files.readString(this.file().toPath()), Data.class);
      } catch (Exception e) {
         this.plugin.getLogger().warning("Could not read web access data: " + e.getMessage());
      }
      if (this.data == null) {
         this.data = new Data();
         this.data.id = random(12);
         this.data.agent = random(32);
      }
      // Gson fills plain collections; swap in the thread-safe ones.
      this.data.grants = new ConcurrentHashMap<>(this.data.grants);
      this.data.users = new CopyOnWriteArrayList<>(this.data.users);
      if (!this.data.users.isEmpty()) {
         this.map.load();
         this.map.scanAll();
      }
      this.timer = Sched.timer(this.plugin, this::tick, 40L, 2L);
   }

   public void shutdown() {
      if (this.timer != null) this.timer.cancel();
      if (this.map != null && !this.data.users.isEmpty()) this.map.save();
   }

   private synchronized void persist() {
      try {
         this.file().getParentFile().mkdirs();
         Files.writeString(this.file().toPath(), GSON.toJson(this.data));
      } catch (IOException e) {
         this.plugin.getLogger().warning("Could not save web access data: " + e.getMessage());
      }
   }

   private void say(CommandSender to, NamedTextColor color, String text) {
      to.sendMessage(this.plugin.getMessageManager().component("prefix", java.util.Map.of()).append(Component.text(text, color)));
   }

   private static String random(int bytes) {
      byte[] b = new byte[bytes];
      RANDOM.nextBytes(b);
      return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
   }

   private void logout(java.util.function.Predicate<User> which) {
      if (!this.data.users.removeIf(which)) return;
      this.persist();
      this.nextAt = 0;
      if (this.data.users.isEmpty()) this.map.clear();
   }

   /** /fo web [grant <player> <viewer|administrator> | revoke <player> | list | logout [player]] */
   public void command(CommandSender sender, String[] args) {
      if (this.map == null) {
         this.say(sender, NamedTextColor.RED, "The web map is turned off.");
         return;
      }
      String sub = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
      boolean console = sender instanceof ConsoleCommandSender;
      switch (sub) {
         case "grant", "revoke" -> {
            if (!console) {
               this.say(sender, NamedTextColor.RED, "Only the console can change web access.");
               return;
            }
            String role = args.length > 3 ? args[3].toLowerCase(Locale.ROOT) : "";
            if (args.length < 3 || sub.equals("grant") && !role.equals("viewer") && !role.equals("administrator")) {
               this.say(sender, NamedTextColor.YELLOW, "fo web grant <player> <viewer|administrator> | fo web revoke <player>");
               return;
            }
            OfflinePlayer target = Bukkit.getPlayerExact(args[2]);
            if (target == null) target = Bukkit.getOfflinePlayerIfCached(args[2]);
            if (target == null) {
               this.say(sender, NamedTextColor.RED, "That player has never joined.");
               return;
            }
            String uuid = target.getUniqueId().toString();
            if (sub.equals("grant")) this.data.grants.put(uuid, role);
            else this.data.grants.remove(uuid);
            // A changed role always needs a fresh login.
            this.logout(u -> u.uuid.equals(uuid));
            this.persist();
            this.say(sender, NamedTextColor.GREEN, sub.equals("grant") ? args[2] + " is now a web " + role + "." : "Web access removed from " + args[2] + ".");
         }
         case "list" -> {
            if (!console) {
               this.say(sender, NamedTextColor.RED, "Console only.");
               return;
            }
            this.data.grants.forEach((uuid, role) -> this.say(sender, NamedTextColor.GRAY,
               Bukkit.getOfflinePlayer(UUID.fromString(uuid)).getName() + ": " + role));
            this.say(sender, NamedTextColor.GRAY, this.data.users.size() + " browser(s) logged in.");
         }
         case "logout" -> {
            if (sender instanceof Player p) this.logout(u -> u.uuid.equals(p.getUniqueId().toString()));
            else this.logout(u -> args.length < 3 || u.name.equalsIgnoreCase(args[2]));
            this.say(sender, NamedTextColor.GREEN, "Logged out.");
         }
         default -> {
            this.persist();
            String link = this.base() + "/live/" + this.data.id;
            sender.sendMessage(this.plugin.getMessageManager().component("prefix", java.util.Map.of())
               .append(Component.text(link, NamedTextColor.AQUA, net.kyori.adventure.text.format.TextDecoration.UNDERLINED)
                  .clickEvent(net.kyori.adventure.text.event.ClickEvent.openUrl(link))));
         }
      }
   }

   private String base() {
      return this.settings.getString("url", "").replaceAll("/+$", "");
   }

   private void tick() {
      this.ticks += 2;
      if (this.data.grants.isEmpty() && this.data.users.isEmpty()) return;
      long now = System.currentTimeMillis();
      this.logout(u -> u.expiresAt <= now);
      boolean used = !this.data.users.isEmpty();
      if (used) {
         this.map.pump(this.settings.getInt("chunks-per-pass", 4));
         if (this.ticks % 1200 == 0) this.map.refreshLoaded();
         if (this.ticks % 1200 == 600) Sched.async(this.plugin, this.map::save);
      }
      if (this.ticks % 20 != 0 || this.inFlight || now < this.nextAt) return;
      this.sync(used && this.awake ? this.actions.state(this.map.pending()) : null);
   }

   private void sync(JsonObject state) {
      this.inFlight = true;
      JsonObject body = new JsonObject();
      body.add("users", GSON.toJsonTree(this.data.users));
      JsonObject roles = new JsonObject();
      this.data.grants.forEach(roles::addProperty);
      body.add("roles", roles);
      body.add("state", state);
      JsonArray sending = this.results.deepCopy();
      body.add("results", sending);
      long from = this.cursor, seen = this.epoch;
      boolean wantTiles = this.awake && !this.data.users.isEmpty();
      Sched.async(this.plugin, () -> {
         try {
            List<WorldMap.Tile> batch = wantTiles && seen != 0 ? this.map.since(from, 400) : List.of();
            JsonArray tiles = new JsonArray();
            for (WorldMap.Tile t : batch) {
               JsonArray a = new JsonArray();
               a.add(t.world());
               a.add(t.x());
               a.add(t.z());
               a.add(t.rgb());
               tiles.add(a);
            }
            body.add("tiles", tiles);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(bytes)) {
               gz.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            HttpRequest request = HttpRequest.newBuilder(URI.create(this.base() + "/api/v1/live/" + this.data.id + "/sync"))
               .timeout(Duration.ofSeconds(20)).header("X-Agent-Key", this.data.agent).header("Content-Type", "application/json")
               .header("Content-Encoding", "gzip").POST(HttpRequest.BodyPublishers.ofByteArray(bytes.toByteArray())).build();
            HttpResponse<String> res = this.http.send(request, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
            JsonObject reply = JsonParser.parseString(res.body()).getAsJsonObject();
            Sched.run(this.plugin, () -> this.reply(reply, batch, sending.size()));
         } catch (Exception e) {
            this.nextAt = System.currentTimeMillis() + 10_000;
            this.inFlight = false;
         }
      });
   }

   private void reply(JsonObject reply, List<WorldMap.Tile> sent, int delivered) {
      for (int i = 0; i < delivered; i++) this.results.remove(0);
      long next = reply.get("epoch").getAsLong();
      if (next != this.epoch) {
         this.epoch = next;
         this.cursor = 0;
      } else if (!sent.isEmpty()) {
         this.cursor = sent.get(sent.size() - 1).seq();
      }
      this.awake = reply.get("awake").getAsBoolean();
      this.nextAt = 0;
      this.inFlight = false;
      reply.getAsJsonArray("logins").forEach(el -> this.prompt(el.getAsJsonObject()));
      reply.getAsJsonArray("actions").forEach(el -> this.handle(el.getAsJsonObject()));
   }

   private static String clean(JsonObject o, String key, int max) {
      String s = o.has(key) ? o.get(key).getAsString().replaceAll("[^ -~]", "") : "";
      return s.length() > max ? s.substring(0, max) : s;
   }

   private void prompt(JsonObject login) {
      Player p = Bukkit.getPlayerExact(clean(login, "name", 17));
      if (p == null) return;
      String role = this.data.grants.get(p.getUniqueId().toString());
      long now = System.currentTimeMillis();
      if (role == null || now - this.prompted.getOrDefault(p.getUniqueId(), 0L) < 30_000) return;
      this.prompted.put(p.getUniqueId(), now);
      String code = clean(login, "code", 8), hash = clean(login, "hash", 64);
      String text = "A browser wants to log in as you (" + role + ").\nIP: " + clean(login, "ip", 60) + "\nBrowser: " + clean(login, "agent", 90)
         + "\n\nType the code shown in YOUR browser. If this is not you, press Deny.";
      long deadline = now + 60_000;
      this.dialog(p, "Web login", text, true, "Allow", (player, typed) -> {
         if (System.currentTimeMillis() > deadline || !role.equals(this.data.grants.get(player.getUniqueId().toString()))) return;
         if (!code.equalsIgnoreCase(typed.trim())) {
            this.say(player, NamedTextColor.RED, "Wrong code. Nothing was unlocked.");
            return;
         }
         User u = new User();
         u.hash = hash;
         u.uuid = player.getUniqueId().toString();
         u.name = player.getName();
         java.net.URL skin = player.getPlayerProfile().getTextures().getSkin();
         u.skin = skin == null ? "" : skin.toString().replaceFirst("^http:", "https:");
         u.expiresAt = System.currentTimeMillis() + Math.max(5, Math.min(1440, this.settings.getInt("session-minutes", 60))) * 60_000L;
         // One browser per player.
         this.data.users.removeIf(old -> old.uuid.equals(u.uuid));
         this.data.users.add(u);
         this.persist();
         if (this.map.tiles.isEmpty()) this.map.load();
         this.map.scanAll();
         this.nextAt = 0;
         this.plugin.getLogger().info("Web login: " + u.name + " (" + role + ")");
         this.say(player, NamedTextColor.GREEN, "Browser unlocked. /fo web logout locks it.");
      });
   }

   /** The click callback runs on the global thread. */
   private void dialog(Player p, String title, String text, boolean input, String yes, BiConsumer<Player, String> done) {
      ClickCallback.Options once = ClickCallback.Options.builder().uses(1).lifetime(Duration.ofSeconds(60)).build();
      ActionButton allow = ActionButton.create(Component.text(yes), null, 150, DialogAction.customClick((view, audience) -> {
         String typed = input ? String.valueOf(view.getText("code")) : "";
         Sched.run(this.plugin, () -> done.accept(p, typed));
      }, once));
      ActionButton deny = ActionButton.create(Component.text("Deny"), null, 150, null);
      List<DialogInput> inputs = input ? List.of(DialogInput.text("code", Component.text("Code")).maxLength(8).build()) : List.of();
      Dialog dialog = Dialog.create(b -> b.empty()
         .base(DialogBase.builder(Component.text(title)).body(List.of(DialogBody.plainMessage(Component.text(text)))).inputs(inputs).build())
         .type(DialogType.confirmation(allow, deny)));
      Sched.entity(this.plugin, p, () -> p.showDialog(dialog));
   }

   private void handle(JsonObject a) {
      String hash = clean(a, "by", 64);
      User u = this.data.users.stream().filter(x -> x.hash.equals(hash)).findFirst().orElse(null);
      if (u == null || !"administrator".equals(this.data.grants.get(u.uuid))) return;
      String type = a.get("type").getAsString();
      JsonObject args = a.getAsJsonObject("args");
      boolean risky = type.equals("reload") || type.equals("unfreezeAll")
         || type.equals("setting") && clean(args, "path", 100).startsWith("lag-detection.punishment");
      if (!risky) {
         this.execute(u, a);
         return;
      }
      Player p = Bukkit.getPlayer(UUID.fromString(u.uuid));
      if (p == null) {
         this.result(a, "You must be online to confirm this.", false);
         return;
      }
      long deadline = System.currentTimeMillis() + 60_000;
      this.dialog(p, "Confirm web action", type + " " + args, false, "Confirm", (player, ignored) -> {
         if (System.currentTimeMillis() < deadline && this.data.users.contains(u) && "administrator".equals(this.data.grants.get(u.uuid))) {
            this.execute(u, a);
         }
      });
   }

   private void execute(User u, JsonObject a) {
      try {
         this.result(a, this.actions.run(a.get("type").getAsString(), a.getAsJsonObject("args"), UUID.fromString(u.uuid)), true);
         this.plugin.getLogger().info("Web admin " + u.name + ": " + a.get("type").getAsString() + " " + a.get("args"));
      } catch (Exception e) {
         this.result(a, String.valueOf(e.getMessage()), false);
      }
   }

   private void result(JsonObject a, String message, boolean ok) {
      JsonObject r = new JsonObject();
      r.add("id", a.get("id"));
      r.addProperty("message", message);
      r.addProperty("ok", ok);
      this.results.add(r);
   }
}
