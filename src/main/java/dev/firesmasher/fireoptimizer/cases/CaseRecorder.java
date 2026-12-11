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

package dev.firesmasher.fireoptimizer.cases;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.detector.BlockActivityDetector;
import dev.firesmasher.fireoptimizer.detector.LagMachineDetector;
import dev.firesmasher.fireoptimizer.model.LagReport;
import dev.firesmasher.fireoptimizer.util.ChunkUtils;
import dev.firesmasher.fireoptimizer.util.EntityUtils;
import dev.firesmasher.fireoptimizer.util.Sched;
import java.io.ByteArrayOutputStream;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPOutputStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.Plugin;

/**
 * Records a lag case: every tick's duration plus one snapshot per second for a set time,
 * then what the detectors caught, the busiest chunks and the worlds, and uploads it as one JSON
 * document to the FireOptimizer case site, which answers with a link anyone can open.
 */
public final class CaseRecorder {
   private static final int MAX_SECONDS = 300;
   private static final AtomicBoolean RUNNING = new AtomicBoolean();
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.ALWAYS).build();

   private final FireOptimizer plugin;

   /** The cases: section of the jar's own plugin.yml; not in config.yml, so it can't be edited on the server. */
   private ConfigurationSection settings;

   public CaseRecorder(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private ConfigurationSection settings() {
      if (this.settings == null) {
         YamlConfiguration yml = new YamlConfiguration();
         try (java.io.InputStream in = this.plugin.getResource("plugin.yml")) {
            if (in != null) {
               yml.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
            }
         } catch (Exception e) {
            this.plugin.getLogger().warning("Could not read the cases settings from plugin.yml: " + e);
         }
         ConfigurationSection s = yml.getConfigurationSection("cases");
         this.settings = s != null ? s : yml.createSection("cases");
      }
      return this.settings;
   }

   private void say(CommandSender to, NamedTextColor color, String text) {
      to.sendMessage(this.plugin.getMessageManager().component("prefix", java.util.Map.of()).append(Component.text(text, color)));
   }

   /** /fo case [seconds] [note...] */
   public void command(CommandSender sender, String[] args) {
      ConfigurationSection cfg = this.settings();
      if (!cfg.getBoolean("enabled", true)) {
         this.say(sender, NamedTextColor.RED, "Case uploads are turned off in this build of FireOptimizer.");
         return;
      }
      int seconds = Math.max(5, Math.min(MAX_SECONDS, cfg.getInt("default-seconds", 30)));
      int noteFrom = 1;
      if (args.length > 1) {
         try {
            seconds = Math.max(5, Math.min(MAX_SECONDS, Integer.parseInt(args[1])));
            noteFrom = 2;
         } catch (NumberFormatException ignored) {
         }
      }
      String note = args.length > noteFrom ? String.join(" ", java.util.Arrays.copyOfRange(args, noteFrom, args.length)) : "";
      if (note.length() > 200) {
         note = note.substring(0, 200);
      }
      if (!RUNNING.compareAndSet(false, true)) {
         this.say(sender, NamedTextColor.RED, "A case is already being recorded. Wait for its link.");
         return;
      }
      this.say(sender, NamedTextColor.YELLOW, "Recording a " + seconds + "s case. Keep playing normally; the link comes when it ends.");
      new Session(sender, seconds, note).start();
   }

   private final class Session implements Listener {
      private final CommandSender sender;
      private final int seconds;
      private final String note;
      private final long startedAt = System.currentTimeMillis();
      private final float[] ticks;
      private int tickCount;
      private long lastNanos;
      private final JsonArray samples = new JsonArray();
      private Sched.Handle tickTimer;
      private Sched.Handle sampleTimer;

      Session(CommandSender sender, int seconds, String note) {
         this.sender = sender;
         this.seconds = seconds;
         this.note = note;
         this.ticks = new float[seconds * 20 + 40];
      }

      private synchronized void addTick(double ms) {
         if (this.tickCount < this.ticks.length) {
            this.ticks[this.tickCount++] = (float) ms;
         }
      }

      @EventHandler
      public void onTickEnd(ServerTickEndEvent event) {
         this.addTick(event.getTickDuration());
      }

      void start() {
         Plugin p = CaseRecorder.this.plugin;
         if (Sched.FOLIA) {
            // Folia has no single server tick: time the global region's ticks instead.
            this.lastNanos = System.nanoTime();
            this.tickTimer = Sched.timer(p, () -> {
               long now = System.nanoTime();
               this.addTick((now - this.lastNanos) / 1_000_000.0);
               this.lastNanos = now;
            }, 1L, 1L);
         } else {
            Bukkit.getPluginManager().registerEvents(this, p);
         }
         this.sampleTimer = Sched.timer(p, this::sample, 20L, 20L);
         Sched.later(p, this::finish, this.seconds * 20L + 5L);
      }

      private void sample() {
         JsonObject s = new JsonObject();
         double[] tps = Sched.tps();
         Runtime rt = Runtime.getRuntime();
         s.addProperty("t", System.currentTimeMillis() - this.startedAt);
         s.addProperty("tps", round(tps[0]));
         s.addProperty("mspt", round(Sched.mspt()));
         s.addProperty("ramUsed", rt.totalMemory() - rt.freeMemory());
         s.addProperty("ramMax", rt.maxMemory());
         s.addProperty("cpu", round(cpu()));
         s.addProperty("players", Bukkit.getOnlinePlayers().size());
         synchronized (this.samples) {
            this.samples.add(s);
         }
      }

      private void finish() {
         if (this.tickTimer != null) {
            this.tickTimer.cancel();
         }
         if (this.sampleTimer != null) {
            this.sampleTimer.cancel();
         }
         HandlerList.unregisterAll(this);
         JsonObject doc;
         try {
            doc = this.build();
         } catch (RuntimeException e) {
            RUNNING.set(false);
            CaseRecorder.this.plugin.getLogger().warning("Could not build the case: " + e);
            CaseRecorder.this.say(this.sender, NamedTextColor.RED, "Could not build the case. Check the console.");
            return;
         }
         Sched.async(CaseRecorder.this.plugin, () -> this.upload(doc));
      }

      private JsonObject build() {
         FireOptimizer p = CaseRecorder.this.plugin;
         JsonObject doc = new JsonObject();
         doc.addProperty("format", "fireoptimizer-case");
         doc.addProperty("v", 1);
         doc.addProperty("createdAt", this.startedAt);
         doc.addProperty("durationMs", System.currentTimeMillis() - this.startedAt);
         doc.addProperty("note", this.note);

         JsonObject server = new JsonObject();
         server.addProperty("platform", Sched.FOLIA ? "Folia" : Bukkit.getName());
         server.addProperty("version", Bukkit.getVersion());
         server.addProperty("minecraft", Bukkit.getMinecraftVersion());
         server.addProperty("plugin", p.getPluginMeta().getVersion());
         server.addProperty("java", System.getProperty("java.version"));
         server.addProperty("os", System.getProperty("os.name") + " " + System.getProperty("os.arch"));
         server.addProperty("cores", Runtime.getRuntime().availableProcessors());
         server.addProperty("maxMemory", Runtime.getRuntime().maxMemory());
         server.addProperty("uptimeMs", ManagementFactory.getRuntimeMXBean().getUptime());
         server.addProperty("maxPlayers", Bukkit.getMaxPlayers());
         server.addProperty("viewDistance", Bukkit.getViewDistance());
         server.addProperty("simulationDistance", Bukkit.getSimulationDistance());
         server.addProperty("onlineMode", Bukkit.getOnlineMode());
         doc.add("server", server);

         JsonObject ticks = new JsonObject();
         ticks.addProperty("kind", Sched.FOLIA ? "interval" : "duration");
         JsonArray ms = new JsonArray();
         synchronized (this) {
            for (int i = 0; i < this.tickCount; i++) {
               ms.add(round(this.ticks[i]));
            }
         }
         ticks.add("ms", ms);
         doc.add("ticks", ticks);
         synchronized (this.samples) {
            doc.add("samples", this.samples.deepCopy());
         }

         JsonArray worlds = new JsonArray();
         List<ChunkRow> chunks = new ArrayList<>();
         for (World world : Bukkit.getWorlds()) {
            JsonObject w = new JsonObject();
            w.addProperty("name", world.getName());
            w.addProperty("env", world.getEnvironment().name());
            w.addProperty("players", world.getPlayers().size());
            try {
               w.addProperty("chunks", ChunkUtils.loadedChunks(world));
               EntityUtils.Counts c = EntityUtils.count(world);
               w.addProperty("entities", c.total());
               w.addProperty("living", c.living());
               w.addProperty("items", c.items());
               w.addProperty("mobs", c.mobs());
               w.addProperty("villagers", c.villagers());
               w.addProperty("projectiles", c.projectiles());
            } catch (RuntimeException ignored) {
               // Folia may refuse cross-region reads; the world is still listed.
            }
            worlds.add(w);
            if (!Sched.FOLIA) {
               for (Chunk chunk : world.getLoadedChunks()) {
                  int e = chunk.getEntities().length;
                  int b = chunk.getTileEntities(false).length;
                  if (e + b > 0) {
                     chunks.add(new ChunkRow(world.getName(), chunk.getX(), chunk.getZ(), e, b));
                  }
               }
            }
         }
         doc.add("worlds", worlds);
         chunks.sort(Comparator.comparingInt(ChunkRow::score).reversed());
         JsonArray chunkArr = new JsonArray();
         for (ChunkRow c : chunks.subList(0, Math.min(40, chunks.size()))) {
            JsonObject o = new JsonObject();
            o.addProperty("world", c.world());
            o.addProperty("x", c.x());
            o.addProperty("z", c.z());
            o.addProperty("entities", c.entities());
            o.addProperty("blockEntities", c.blocks());
            chunkArr.add(o);
         }
         doc.add("chunks", chunkArr);

         JsonArray machines = new JsonArray();
         for (LagMachineDetector.ConfirmedMachine m : p.getLagDetectionManager().recentConfirmed()) {
            if (machines.size() >= 60) {
               break;
            }
            JsonObject o = new JsonObject();
            o.addProperty("id", m.id());
            o.addProperty("type", m.analysis().machine().type());
            o.addProperty("activity", m.activityType());
            o.addProperty("world", m.location().getWorld() == null ? "?" : m.location().getWorld().getName());
            o.addProperty("x", m.location().getBlockX());
            o.addProperty("y", m.location().getBlockY());
            o.addProperty("z", m.location().getBlockZ());
            o.addProperty("severity", m.analysis().severity());
            o.addProperty("events", m.analysis().events());
            o.addProperty("eventsPerSecond", round(m.analysis().eventsPerSecond()));
            o.addProperty("components", m.analysis().machine().components().size());
            o.addProperty("player", m.player());
            machines.add(o);
         }
         doc.add("machines", machines);

         List<BlockActivityDetector.ActivitySnapshot> acts = new ArrayList<>(p.getLagDetectionManager().activitySnapshots());
         acts.sort(Comparator.comparingInt(BlockActivityDetector.ActivitySnapshot::count).reversed());
         JsonArray activity = new JsonArray();
         for (BlockActivityDetector.ActivitySnapshot a : acts.subList(0, Math.min(60, acts.size()))) {
            JsonObject o = new JsonObject();
            o.addProperty("world", a.world());
            o.addProperty("x", a.x());
            o.addProperty("y", a.y());
            o.addProperty("z", a.z());
            o.addProperty("type", a.type());
            o.addProperty("count", a.count());
            o.addProperty("threshold", a.threshold());
            o.addProperty("at", a.timestamp());
            activity.add(o);
         }
         doc.add("activity", activity);

         List<LagReport.Source> history = p.getLagDetectionManager().history();
         JsonArray detections = new JsonArray();
         for (LagReport.Source s : history.subList(Math.max(0, history.size() - 60), history.size())) {
            JsonObject o = new JsonObject();
            o.addProperty("world", s.world());
            o.addProperty("x", s.blockX());
            o.addProperty("y", s.blockY());
            o.addProperty("z", s.blockZ());
            o.addProperty("type", s.detectionType());
            o.addProperty("severity", s.severity());
            o.addProperty("count", s.activityCount());
            o.addProperty("at", s.detectedAt());
            o.addProperty("result", s.mitigationResult());
            detections.add(o);
         }
         doc.add("detections", detections);

         JsonArray plugins = new JsonArray();
         for (Plugin other : Bukkit.getPluginManager().getPlugins()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", other.getName());
            o.addProperty("version", other.getPluginMeta().getVersion());
            o.addProperty("enabled", other.isEnabled());
            plugins.add(o);
         }
         doc.add("plugins", plugins);
         return doc;
      }

      private void upload(JsonObject doc) {
         FireOptimizer p = CaseRecorder.this.plugin;
         try {
            String url = CaseRecorder.this.settings().getString("upload-url", "").trim();
            if (url.isEmpty()) {
               throw new IllegalStateException("cases.upload-url is missing from plugin.yml");
            }
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(buf)) {
               gz.write(doc.toString().getBytes(StandardCharsets.UTF_8));
            }
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
               .timeout(Duration.ofSeconds(30))
               .header("Content-Type", "application/json")
               .header("Content-Encoding", "gzip")
               .header("User-Agent", "FireOptimizer/" + p.getPluginMeta().getVersion())
               .POST(HttpRequest.BodyPublishers.ofByteArray(buf.toByteArray()))
               .build();
            HttpResponse<String> res = HTTP.send(req, HttpResponse.BodyHandlers.ofString());
            JsonObject body;
            try {
               body = JsonParser.parseString(res.body()).getAsJsonObject();
            } catch (RuntimeException notJson) {
               throw new IllegalStateException("server answered HTTP " + res.statusCode() + " with a non-JSON reply from " + res.uri());
            }
            if (res.statusCode() != 201 || !body.has("url")) {
               String why = body.has("error") ? body.get("error").getAsString() : "HTTP " + res.statusCode();
               throw new IllegalStateException(why);
            }
            String link = body.get("url").getAsString();
            p.getLogger().info("Case uploaded: " + link + " (delete key: " + (body.has("deleteKey") ? body.get("deleteKey").getAsString() : "?") + ")");
            this.sender.sendMessage(p.getMessageManager().component("prefix", java.util.Map.of())
               .append(Component.text("Case ready: ", NamedTextColor.YELLOW))
               .append(Component.text(link, NamedTextColor.WHITE).clickEvent(ClickEvent.openUrl(link))));
         } catch (Exception e) {
            p.getLogger().warning("Case upload failed: " + e);
            CaseRecorder.this.say(this.sender, NamedTextColor.RED, "Case upload failed: " + e.getMessage());
         } finally {
            RUNNING.set(false);
         }
      }
   }

   private record ChunkRow(String world, int x, int z, int entities, int blocks) {
      int score() {
         return this.entities + this.blocks;
      }
   }

   private static double round(double v) {
      return Double.isFinite(v) ? Math.round(v * 100.0) / 100.0 : 0.0;
   }

   private static double cpu() {
      try {
         if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            double v = os.getProcessCpuLoad();
            return v < 0 ? 0 : v * 100.0;
         }
      } catch (Throwable ignored) {
      }
      return 0;
   }
}
