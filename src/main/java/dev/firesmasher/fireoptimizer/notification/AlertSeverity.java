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

import java.util.Locale;
import org.bukkit.Sound;

public enum AlertSeverity {
   LOW("BLOCK_NOTE_BLOCK_PLING"),
   MEDIUM("BLOCK_NOTE_BLOCK_BELL"),
   HIGH("BLOCK_ANVIL_LAND"),
   CRITICAL("ENTITY_ENDER_DRAGON_GROWL");

   private final String defaultSoundKey;

   AlertSeverity(String defaultSoundKey) {
      this.defaultSoundKey = defaultSoundKey;
   }

   public String defaultSoundKey() {
      return this.defaultSoundKey;
   }

   public Sound defaultSound() {
      return switch (this) {
         case LOW -> Sound.BLOCK_NOTE_BLOCK_PLING;
         case MEDIUM -> Sound.BLOCK_NOTE_BLOCK_BELL;
         case HIGH -> Sound.BLOCK_ANVIL_LAND;
         case CRITICAL -> Sound.ENTITY_ENDER_DRAGON_GROWL;
      };
   }

   public static AlertSeverity parse(String severity) {
      if (severity == null) {
         return LOW;
      }

      try {
         return valueOf(severity.trim().toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException exception) {
         return LOW;
      }
   }
}
