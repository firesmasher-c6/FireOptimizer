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

package dev.firesmasher.fireoptimizer.gui;

import io.papermc.paper.dialog.DialogResponseView;
import java.util.List;

/**
 * One editable setting: where it lives in config.yml, what kind of input edits it and, for sliders, its range.
 * {@code id} names the label in messages.yml ({@code gui.settings.fields.<category>.<id>}).
 */
@SuppressWarnings("UnstableApiUsage")
public record Field(String id, String path, Kind kind, double min, double max, double step, List<String> options) {
   public enum Kind {
      TOGGLE,
      INTEGER,
      DECIMAL,
      CHOICE
   }

   public static Field toggle(String id, String path) {
      return new Field(id, path, Kind.TOGGLE, 0, 0, 0, List.of());
   }

   public static Field integer(String id, String path, int min, int max, int step) {
      return new Field(id, path, Kind.INTEGER, min, max, step, List.of());
   }

   public static Field decimal(String id, String path, double min, double max, double step) {
      return new Field(id, path, Kind.DECIMAL, min, max, step, List.of());
   }

   public static Field choice(String id, String path, String... options) {
      return new Field(id, path, Kind.CHOICE, 0, 0, 0, List.of(options));
   }

   /**
    * Dialog input names may only contain letters, digits and underscores, but config paths contain dots and dashes
    * ("lag-detection.enabled"), so inputs are named with this sanitised form of the path.
    */
   public static String key(String path) {
      return path.replaceAll("[^A-Za-z0-9_]", "_");
   }

   public String key() {
      return key(this.path);
   }

   /** Reads this field's submitted value out of a dialog response; {@code null} when the client sent nothing for it. */
   Object read(DialogResponseView view) {
      return switch (this.kind) {
         case TOGGLE -> view.getBoolean(this.key());
         case INTEGER -> {
            Float value = view.getFloat(this.key());
            yield value == null ? null : (Object)Math.round(value);
         }
         case DECIMAL -> {
            Float value = view.getFloat(this.key());
            yield value == null ? null : (Object)(Math.round(value * 100.0) / 100.0);
         }
         case CHOICE -> view.getText(this.key());
      };
   }
}
