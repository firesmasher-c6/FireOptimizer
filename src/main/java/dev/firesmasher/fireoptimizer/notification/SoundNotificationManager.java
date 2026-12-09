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

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.util.Locale;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

public final class SoundNotificationManager {
   private final FireOptimizer plugin;
   private final DetectionSoundThrottle detectionSoundThrottle = new DetectionSoundThrottle();

   public SoundNotificationManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void alertDetection(Player player, String machineId) {
      if (player.hasPermission(this.plugin.getSettings().getString("notifications.alert-permission", "fireoptimizer.alerts")) && this.plugin.getSettings().getBoolean("sound-alerts.enabled", true)) {
         long now = System.currentTimeMillis();
         long cooldown = Math.max(0L, this.plugin.getSettings().getLong("sound-alerts.cooldown-seconds", 30L)) * 1000L;
         if (this.detectionSoundThrottle.shouldPlay(player.getUniqueId(), machineId, now, cooldown)) {
            String configured = this.plugin.getSettings().getString("sound-alerts.sound", "BLOCK_NOTE_BLOCK_PLING");
            Sound sound = this.resolve(configured, Sound.BLOCK_NOTE_BLOCK_PLING);
            float volume = (float)Math.max(0.0, Math.min(1.0, this.plugin.getSettings().getDouble("sound-alerts.volume", 1.0)));
            float pitch = (float)Math.max(0.5, Math.min(2.0, this.plugin.getSettings().getDouble("sound-alerts.pitch", 1.0)));
            player.playSound(player.getLocation(), sound, volume, pitch);
         }
      }
   }

   public Sound resolve(String configured, Sound fallback) {
      if (configured != null && !configured.isBlank()) {
         NamespacedKey key = NamespacedKey.fromString(configured.trim().toLowerCase(Locale.ROOT));
         if (key != null) {
            Sound registered = (Sound)Registry.SOUNDS.get(key);
            if (registered != null) {
               return registered;
            }
         }

         String legacy = configured.trim().toUpperCase(Locale.ROOT);

         for (Sound sound : Registry.SOUNDS) {
            if (sound.key().value().replace('.', '_').toUpperCase(Locale.ROOT).equals(legacy)) {
               return sound;
            }
         }

         this.plugin.getLogger().warning("Invalid detection-alert sound '" + configured + "'; using " + fallback + ".");
         return fallback;
      } else {
         return fallback;
      }
   }
}
