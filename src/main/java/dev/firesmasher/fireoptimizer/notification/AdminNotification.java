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

package dev.firesmasher.fireoptimizer.notification;

import dev.firesmasher.fireoptimizer.util.Sched;
import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.manager.MessageManager;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public final class AdminNotification {
   private final FireOptimizer plugin;
   private final SoundNotificationManager soundManager;
   private final Map<String, Long> detectionAlerts = new ConcurrentHashMap<>();

   public AdminNotification(FireOptimizer plugin, SoundNotificationManager soundManager) {
      this.plugin = plugin;
      this.soundManager = soundManager;
   }

   public void detected(Location location, String reason, String machineId, String playerName, boolean frozen, String freezeStatus) {
      if (this.plugin.getSettings().getBoolean("notifications.detection-alerts", true)
         && this.plugin.getSettings().getBoolean("notifications.enabled", true)
         && !this.isDuplicate(machineId)) {
         Map<String, ?> placeholders = Map.of(
            "player",
            safeOwner(playerName),
            "world",
            location.getWorld().getName(),
            "x",
            location.getBlockX(),
            "y",
            location.getBlockY(),
            "z",
            location.getBlockZ(),
            "reason",
            reason,
            "id",
            machineId == null ? "unknown" : machineId,
            "cause",
            cause(freezeStatus)
         );
         String key = frozen ? "detection.frozen" : "detection.not-frozen";
         Component message = this.lines(placeholders, key + ".title", "detection.player", "detection.world", "detection.location", "detection.reason", key + ".summary");
         boolean messageOp = this.plugin.getSettings().getBoolean("notifications.types.message-op", true);
         boolean broadcast = this.plugin.getSettings().getBoolean("notifications.types.broadcast", false);
         if (messageOp || broadcast) {
            this.sendChat(message, broadcast);
         }

         boolean actionbarOp = this.plugin.getSettings().getBoolean("notifications.types.actionbar-op", false);
         boolean actionbarGlobal = this.plugin.getSettings().getBoolean("notifications.types.actionbar-global", false);
         if (actionbarOp || actionbarGlobal) {
            this.sendActionbar(this.plugin.getMessageManager().component("detection.actionbar." + (frozen ? "frozen" : "not-frozen"), placeholders), actionbarGlobal);
         }

         if (this.plugin.getSettings().getBoolean("sound-alerts.enabled", true)) {
            for (Player player : this.plugin.getServer().getOnlinePlayers()) {
               if (player.hasPermission(this.alertPermission())) {
                  this.soundManager.alertDetection(player, machineId);
               }
            }
         }

         this.plugin
            .getLogger()
            .info(
               "Confirmed lag machine at "
                  + location.getWorld().getName()
                  + " "
                  + location.getBlockX()
                  + ","
                  + location.getBlockY()
                  + ","
                  + location.getBlockZ()
                  + " | owner="
                  + safeOwner(playerName)
               + " | "
               + (frozen ? "FROZEN" : "NOT FROZEN")
            );
      }
   }

   private Component lines(Map<String, ?> placeholders, String... paths) {
      MessageManager messages = this.plugin.getMessageManager();
      Component output = Component.empty();

      for (String path : paths) {
         if (!output.equals(Component.empty())) {
            output = output.append(Component.newline());
         }

         output = output.append(messages.component(path, placeholders));
      }

      return output;
   }

   private String alertPermission() {
      return this.plugin.getSettings().getString("notifications.alert-permission", "fireoptimizer.alerts");
   }

   private void sendChat(Component component, boolean everyone) {
      if (this.plugin.getSettings().getBoolean("notifications.console-alerts", true)) {
         this.plugin.getServer().getConsoleSender().sendMessage(component);
      }

      String permission = this.alertPermission();
      for (Player player : this.plugin.getServer().getOnlinePlayers()) {
         if (everyone || player.hasPermission(permission)) {
            player.sendMessage(component);
         }
      }
   }

   private void sendActionbar(Component component, boolean everyone) {
      int ticks = Math.max(1, this.plugin.getSettings().getInt("notifications.actionbar-duration-seconds", 5)) * 20;
      String permission = this.alertPermission();
      int[] elapsed = new int[]{0};
      Sched.timer(this.plugin, task -> {
         if (elapsed[0] >= ticks) {
            task.cancel();
            return;
         }

         for (Player player : this.plugin.getServer().getOnlinePlayers()) {
            if (everyone || player.hasPermission(permission)) {
               player.sendActionBar(component);
            }
         }

         elapsed[0] += 40;
      }, 0L, 40L);
   }

   private boolean isDuplicate(String machineId) {
      long now = System.currentTimeMillis();
      long cooldown = Math.max(1L, this.plugin.getSettings().getLong("lag-detection.alerts.repeat-cooldown-seconds", 30L)) * 1000L;
      this.detectionAlerts.entrySet().removeIf(entry -> now - entry.getValue() > cooldown * 3L);
      Long previous = this.detectionAlerts.get(machineId);
      if (previous != null && now - previous < cooldown) {
         return true;
      }

      this.detectionAlerts.put(machineId, now);
      return false;
   }

   private static String cause(String freezeStatus) {
      if (freezeStatus == null || freezeStatus.isBlank()) {
         return "no reason given";
      }

      int colon = freezeStatus.indexOf(':');
      String text = colon >= 0 ? freezeStatus.substring(colon + 1).trim() : freezeStatus.trim();
      return text.isEmpty() ? "no reason given" : text;
   }

   private static String safeOwner(String playerName) {
      return playerName != null && !playerName.isBlank() ? playerName : "Unknown";
   }
}
