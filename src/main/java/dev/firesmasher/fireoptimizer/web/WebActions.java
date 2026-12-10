package dev.firesmasher.fireoptimizer.web;

import com.google.gson.*;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.gui.*;
import dev.firesmasher.fireoptimizer.model.FrozenMachine;
import dev.firesmasher.fireoptimizer.util.Sched;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

/** The dashboard's data and the admin actions; both go through the same managers as the in-game dialogs. */
final class WebActions {
   private final FireOptimizer plugin;

   WebActions(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   private static JsonObject obj(Object... pairs) {
      JsonObject o = new JsonObject();
      for (int i = 0; i < pairs.length; i += 2) {
         Object v = pairs[i + 1];
         String k = (String) pairs[i];
         if (v instanceof JsonElement e) o.add(k, e);
         else if (v instanceof Number n) o.addProperty(k, n);
         else if (v instanceof Boolean b) o.addProperty(k, b);
         else o.addProperty(k, v == null ? "" : String.valueOf(v));
      }
      return o;
   }

   /** Global thread only. */
   JsonObject state(int pendingChunks) {
      FileConfiguration cfg = this.plugin.getSettings();
      var perf = this.plugin.getPerformanceManager().latest();
      JsonObject root = obj("server", Bukkit.getServer().getName() + " " + Bukkit.getMinecraftVersion(), "pendingChunks", pendingChunks,
         "auto", this.plugin.getAutoOptimizationManager().enabled(), "level", this.plugin.getAutoOptimizationManager().level(),
         "profile", this.plugin.getAutoOptimizationManager().profile(), "protection", this.plugin.getProtectionManager().level());
      if (perf != null) {
         root.add("perf", obj("tps", perf.tps1m(), "tps5", perf.tps5m(), "mspt", perf.mspt(), "used", perf.usedMemory(), "max", perf.maxMemory(), "cpu", perf.cpuPercent()));
      }

      JsonArray worlds = new JsonArray();
      var stats = this.plugin.getEntityManager().latest();
      for (World w : Bukkit.getWorlds()) {
         var s = stats.get(w.getName());
         JsonObject o = obj("name", w.getName(), "env", w.getEnvironment(), "redstone", !this.plugin.getRedstoneManager().isWorldDisabled(w.getName()));
         if (s != null) {
            o.addProperty("chunks", s.loadedChunks());
            o.addProperty("entities", s.entities());
            o.addProperty("mobs", s.mobs());
            o.addProperty("items", s.items());
            o.addProperty("villagers", s.villagers());
         }
         worlds.add(o);
      }
      root.add("worlds", worlds);

      JsonArray machines = new JsonArray();
      Set<String> frozen = new HashSet<>();
      for (FrozenMachine m : this.plugin.getFreezeManager().list()) {
         frozen.add(m.id());
         machines.add(obj("kind", "frozen", "id", m.id(), "world", m.world(), "x", m.x(), "y", m.y(), "z", m.z(), "type", m.reason(),
            "status", m.status(), "severity", m.severity(), "activity", m.activityLevel(), "components", m.components().size(), "since", m.frozenAt()));
      }
      for (var m : this.plugin.getLagDetectionManager().recentConfirmed()) {
         if (frozen.contains(m.id()) || m.location().getWorld() == null) continue;
         machines.add(obj("kind", "detected", "id", m.id(), "world", m.location().getWorld().getName(), "x", m.location().getBlockX(),
            "y", m.location().getBlockY(), "z", m.location().getBlockZ(), "type", m.analysis().machine().type(),
            "severity", m.analysis().severity(), "owner", m.player(), "components", m.analysis().machine().components().size()));
      }
      if (perf != null) {
         for (var s : this.plugin.getLagDetectionManager().report(perf).sources()) {
            machines.add(obj("kind", "source", "world", s.world(), "x", s.blockX(), "y", s.blockY(), "z", s.blockZ(), "type", s.detectionType()));
         }
      }
      root.add("machines", machines);

      JsonArray players = new JsonArray();
      for (Player p : Bukkit.getOnlinePlayers()) {
         var l = p.getLocation();
         players.add(obj("name", p.getName(), "world", p.getWorld().getName(), "x", l.getBlockX(), "y", l.getBlockY(), "z", l.getBlockZ()));
      }
      root.add("players", players);

      var warnings = this.plugin.getWarningManager();
      JsonArray records = new JsonArray();
      for (var r : warnings.records()) records.add(obj("id", r.id(), "name", r.name(), "count", r.count(), "max", warnings.maximum()));
      root.add("warnings", records);

      JsonArray settings = new JsonArray();
      for (var category : SettingsCatalog.CATEGORIES) {
         JsonArray fields = new JsonArray();
         for (Field f : category.fields()) {
            JsonArray options = new JsonArray();
            f.options().forEach(options::add);
            fields.add(obj("id", f.id(), "path", f.path(), "kind", f.kind(), "min", f.min(), "max", f.max(), "step", f.step(),
               "options", options, "value", cfg.get(f.path())));
         }
         settings.add(obj("id", category.id(), "fields", fields));
      }
      root.add("settings", settings);
      root.add("redstone", obj("global", this.plugin.getRedstoneManager().enabled(), "onCritical", cfg.getBoolean("protection.redstone-on-critical", true)));
      return root;
   }

   /** Global thread only. Returns the message shown on the page. */
   String run(String type, JsonObject a, UUID creator) {
      String id = a.has("id") ? a.get("id").getAsString() : "";
      var freezer = this.plugin.getFreezeManager();
      DialogKit kit = new DialogKit(this.plugin);
      switch (type) {
         case "freeze" -> {
            var m = this.plugin.getLagDetectionManager().recentConfirmed().stream().filter(c -> c.id().equals(id)).findFirst()
               .orElseThrow(() -> new IllegalStateException("That machine is no longer detected."));
            Sched.region(this.plugin, m.location(), () -> freezer.freeze(m.location(), m.analysis().machine(), m.analysis().machine().type(),
               m.analysis().machine().harmfulBlockCount(), m.analysis().severity()));
            return "Freezing " + id;
         }
         case "freezeAll" -> {
            int[] r = new MachineDialogs(kit, p -> {}).freezeAllDetected();
            return "Frozen " + r[0] + ", failed " + r[1];
         }
         case "unfreeze" -> {
            return freezer.unfreeze(id) ? "Unfrozen " + id : "That machine is gone.";
         }
         case "unfreezeAll" -> {
            return "Unfrozen " + freezer.unfreezeAll();
         }
         case "optimize" -> {
            return String.join(" · ", this.plugin.getOptimizationManager().optimizeNow().actions().stream().map(String::valueOf).toList());
         }
         case "cleanup" -> {
            return this.plugin.getItemOptimizer().requestCleanup(true) ? "Item cleanup started." : "Cleanup could not start.";
         }
         case "reload" -> {
            this.plugin.reloadPlugin();
            return "Reloaded.";
         }
         case "resetWarning" -> {
            this.plugin.getWarningManager().reset(UUID.fromString(id));
            return "Warnings reset.";
         }
         case "setting" -> {
            Field f = SettingsCatalog.CATEGORIES.stream().flatMap(c -> c.fields().stream())
               .filter(x -> x.path().equals(a.get("path").getAsString())).findFirst().orElseThrow(() -> new IllegalStateException("Unknown setting."));
            JsonElement v = a.get("value");
            Object value = switch (f.kind()) {
               case TOGGLE -> v.getAsBoolean();
               case INTEGER -> (int) Math.round(Math.max(f.min(), Math.min(f.max(), v.getAsDouble())));
               case DECIMAL -> Math.max(f.min(), Math.min(f.max(), v.getAsDouble()));
               case CHOICE -> {
                  if (!f.options().contains(v.getAsString())) throw new IllegalStateException("Unknown option.");
                  yield v.getAsString();
               }
            };
            new SettingsDialogs(kit).apply(List.of(f), Map.of(f.path(), value));
            return "Saved.";
         }
         case "redstone" -> {
            List<String> names = Bukkit.getWorlds().stream().map(World::getName).toList();
            Map<String, Object> values = new HashMap<>();
            String key = a.get("key").getAsString();
            boolean on = a.get("value").getAsBoolean();
            if (key.equals("global")) values.put("redstone.enabled", on);
            else if (key.equals("onCritical")) values.put("protection.redstone-on-critical", on);
            for (int i = 0; i < names.size(); i++) {
               values.put("redstone-world-" + i, key.equals("world:" + names.get(i)) ? on : !this.plugin.getRedstoneManager().isWorldDisabled(names.get(i)));
            }
            new RedstoneDialog(kit, p -> {}).save(names, values);
            return "Redstone updated.";
         }
         case "teleport" -> {
            Player p = creator == null ? null : Bukkit.getPlayer(creator);
            World w = Bukkit.getWorld(a.get("world").getAsString());
            if (p == null || w == null || !p.hasPermission("fireoptimizer.teleport")) {
               throw new IllegalStateException("The link's creator must be online with teleport permission.");
            }
            int x = a.get("x").getAsInt(), y = a.get("y").getAsInt(), z = a.get("z").getAsInt();
            Sched.region(this.plugin, w, x >> 4, z >> 4, () -> {
               var spot = MachineDialogs.safeSpot(w, x, y, z);
               Sched.entity(this.plugin, p, () -> p.teleportAsync(spot));
            });
            return "Teleporting " + p.getName();
         }
         default -> throw new IllegalStateException("Unknown action.");
      }
   }
}
