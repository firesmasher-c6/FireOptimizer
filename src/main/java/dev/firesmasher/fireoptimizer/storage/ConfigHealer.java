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

import java.util.ArrayList;
import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Self-healing for YAML files: moves legacy keys, removes unknown keys, repairs wrongly typed values. */
final class ConfigHealer {
   private ConfigHealer() {
   }

   /** Moves each {old, new} pair; an already-set new key wins. The old key is always removed. */
   static List<String> move(YamlConfiguration config, String[][] moves) {
      List<String> notes = new ArrayList<>();
      for (String[] move : moves) {
         if (config.contains(move[0], true)) {
            Object value = config.get(move[0]);
            if (!config.contains(move[1], true) && !(value instanceof ConfigurationSection)) {
               config.set(move[1], value);
            }

            config.set(move[0], null);
            notes.add("migrated " + move[0] + " -> " + move[1]);
         }
      }

      return notes;
   }

   /**
    * The defaults path that describes {@code path}, or null if the key is unknown.
    * Keys directly under a dynamic root (e.g. webhooks.<name>) follow that root's "main" entry,
    * and their "message" subtree follows the top-level "message" section.
    */
   static String template(String path, YamlConfiguration defaults, String[] dynamicRoots) {
      if (defaults.contains(path, true)) {
         return path;
      }

      for (String root : dynamicRoots) {
         if (path.startsWith(root + ".")) {
            String rest = path.substring(root.length() + 1);
            int dot = rest.indexOf('.');
            if (dot < 0) {
               return root;
            }

            String relative = rest.substring(dot + 1);
            String candidate = root + ".main." + relative;
            if (defaults.contains(candidate, true)) {
               return candidate;
            }

            if ((relative.equals("message") || relative.startsWith("message.")) && defaults.contains(relative, true)) {
               return relative;
            }
         }
      }

      return null;
   }

   /** Removes every key inside {@code scope} ("" = whole file) that the defaults do not know. */
   static List<String> prune(YamlConfiguration config, YamlConfiguration defaults, String scope, String[] dynamicRoots) {
      List<String> notes = new ArrayList<>();
      for (String path : new ArrayList<>(config.getKeys(true))) {
         if (!inScope(path, scope) || !config.contains(path, true)) {
            continue;
         }

         if (template(path, defaults, dynamicRoots) == null) {
            config.set(path, null);
            notes.add("removed unknown key " + path);
         }
      }

      return notes;
   }

   /** Resets (or converts) values whose type cannot work, e.g. text where a number or true/false is expected. */
   static List<String> repairTypes(YamlConfiguration config, YamlConfiguration defaults, String scope, String[] dynamicRoots) {
      List<String> notes = new ArrayList<>();
      for (String path : new ArrayList<>(config.getKeys(true))) {
         if (!inScope(path, scope) || !config.contains(path, true)) {
            continue;
         }

         String template = template(path, defaults, dynamicRoots);
         if (template == null || defaults.isConfigurationSection(template)) {
            continue;
         }

         Object fallback = defaults.get(template);
         Object value = config.get(path);
         Object fixed = value;
         if (value instanceof ConfigurationSection) {
            fixed = fallback;
         } else if (fallback instanceof Boolean) {
            if (!(value instanceof Boolean)) {
               String text = String.valueOf(value).trim();
               fixed = text.equalsIgnoreCase("true") ? Boolean.TRUE : text.equalsIgnoreCase("false") ? Boolean.FALSE : fallback;
            }
         } else if (fallback instanceof Number) {
            if (!(value instanceof Number)) {
               try {
                  double parsed = Double.parseDouble(String.valueOf(value).trim());
                  fixed = fallback instanceof Integer || fallback instanceof Long ? (Object)Long.valueOf((long)parsed) : (Object)Double.valueOf(parsed);
                  if (fixed instanceof Long number && fallback instanceof Integer && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE) {
                     fixed = number.intValue();
                  }
               } catch (NumberFormatException exception) {
                  fixed = fallback;
               }
            }
         } else if (fallback instanceof List) {
            if (!(value instanceof List)) {
               fixed = fallback;
            }
         } else if (fallback instanceof String && value != null && !(value instanceof String) && !(value instanceof List)) {
            fixed = String.valueOf(value);
         } else if (fallback instanceof String && value instanceof List) {
            fixed = fallback;
         }

         if (fixed != value && !java.util.Objects.equals(fixed, value)) {
            config.set(path, fixed);
            notes.add("repaired invalid value at " + path);
         }
      }

      return notes;
   }

   private static boolean inScope(String path, String scope) {
      return scope.isEmpty() || path.equals(scope) || path.startsWith(scope + ".");
   }
}
