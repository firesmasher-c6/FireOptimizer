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

package dev.firesmasher.fireoptimizer.command;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.util.Sched;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;

/** /fo version: running version, whether this server is supported, and the newest release on Modrinth. */
final class VersionCommand {
   private static final String API = "https://api.modrinth.com/v2/project/fireoptimizer/version";
   private static final long CACHE_MILLIS = 10L * 60L * 1000L;
   private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
   private final FireOptimizer plugin;
   private volatile Latest cached;
   private volatile long cachedAt;

   private record Latest(String version, String date, String games) {
   }

   VersionCommand(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   void run(CommandSender sender) {
      String running = this.plugin.getPluginMeta().getVersion();
      String minecraft = Bukkit.getMinecraftVersion();
      String platform = Sched.FOLIA ? "Folia" : Bukkit.getName();
      int minPatch = Sched.FOLIA ? 11 : 6;
      this.send(sender, "version.title", "version", running);
      this.send(sender, "version.server", "platform", platform, "minecraft", minecraft, "java", System.getProperty("java.version"));
      this.send(sender, supported(minecraft, minPatch) ? "version.compat-ok" : "version.compat-no", "minecraft", minecraft, "min", "1.21." + minPatch);
      Latest fresh = this.cached;
      if (fresh != null && System.currentTimeMillis() - this.cachedAt < CACHE_MILLIS) {
         this.report(sender, running, fresh);
         return;
      }

      this.send(sender, "version.checking");
      Sched.async(this.plugin, () -> {
         try {
            Latest latest = fetch();
            this.cached = latest;
            this.cachedAt = System.currentTimeMillis();
            this.report(sender, running, latest);
         } catch (Exception exception) {
            this.plugin.getLogger().log(Level.FINE, "Modrinth version check failed", exception);
            String reason = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
            this.send(sender, "version.failed", "reason", reason);
         }
      });
   }

   private void report(CommandSender sender, String running, Latest latest) {
      this.send(sender, "version.latest", "latest", latest.version(), "date", latest.date(), "games", latest.games());
      this.send(sender, newer(latest.version(), running) ? "version.outdated" : "version.up-to-date", "latest", latest.version());
      this.send(sender, "version.link");
   }

   private void send(CommandSender sender, String path, Object... keyValues) {
      Map<String, Object> placeholders = new java.util.LinkedHashMap<>();
      for (int i = 0; i + 1 < keyValues.length; i += 2) {
         placeholders.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
      }

      sender.sendMessage(this.plugin.getMessageManager().component(path, placeholders));
   }

   private static Latest fetch() throws Exception {
      HttpRequest request = HttpRequest.newBuilder(URI.create(API))
         .timeout(Duration.ofSeconds(10))
         .header("User-Agent", "firesmasher-c6/FireOptimizer (modrinth.com/plugin/fireoptimizer)")
         .header("Accept", "application/json")
         .GET()
         .build();
      HttpResponse<String> response = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
         throw new IllegalStateException("HTTP " + response.statusCode());
      }

      JsonArray versions = JsonParser.parseString(response.body()).getAsJsonArray();
      JsonObject pick = null;
      for (JsonElement element : versions) {
         JsonObject version = element.getAsJsonObject();
         if (pick == null) {
            pick = version;
         }

         if ("release".equals(version.has("version_type") ? version.get("version_type").getAsString() : "")) {
            pick = version;
            break;
         }
      }

      if (pick == null) {
         throw new IllegalStateException("no versions published");
      }

      List<String> games = new ArrayList<>();
      for (JsonElement game : pick.getAsJsonArray("game_versions")) {
         games.add(game.getAsString());
      }

      String range = games.isEmpty() ? "unknown" : games.size() == 1 ? games.get(0) : games.get(0) + " to " + games.get(games.size() - 1);
      String date = pick.has("date_published") ? pick.get("date_published").getAsString() : "";
      return new Latest(pick.get("version_number").getAsString(), date.length() >= 10 ? date.substring(0, 10) : date, range);
   }

   /** Paper supports 1.21.6+, Folia 1.21.11+; the year-style 26.x versions and newer are supported on both. */
   static boolean supported(String minecraft, int minPatch) {
      int[] v = numbers(minecraft);
      if (v.length == 0) {
         return false;
      }

      if (v[0] > 1) {
         return true;
      }

      int minor = v.length > 1 ? v[1] : 0;
      int patch = v.length > 2 ? v[2] : 0;
      return v[0] == 1 && (minor > 21 || minor == 21 && patch >= minPatch);
   }

   static boolean newer(String latest, String running) {
      if (latest.equals(running)) {
         return false;
      }

      int[] a = numbers(latest);
      int[] b = numbers(running);
      for (int i = 0; i < Math.max(a.length, b.length); i++) {
         int x = i < a.length ? a[i] : 0;
         int y = i < b.length ? b[i] : 0;
         if (x != y) {
            return x > y;
         }
      }

      return false;
   }

   private static int[] numbers(String text) {
      List<Integer> out = new ArrayList<>();
      for (String part : text.split("[^0-9]+")) {
         if (!part.isEmpty()) {
            try {
               out.add(Integer.parseInt(part));
            } catch (NumberFormatException ignored) {
               // skip absurdly long digit runs
            }
         }
      }

      return out.stream().mapToInt(Integer::intValue).toArray();
   }
}
