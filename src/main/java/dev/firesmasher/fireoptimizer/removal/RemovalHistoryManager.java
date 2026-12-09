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

package dev.firesmasher.fireoptimizer.removal;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.stream.Collectors;

public final class RemovalHistoryManager implements AutoCloseable {
   private final FireOptimizer plugin;
   private final Map<UUID, RemovalHistoryManager.Operation> operations = new LinkedHashMap<>();
   private final ThreadPoolExecutor writer = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(128), task -> {
      Thread thread = new Thread(task, "FireOptimizer-removal-history");
      thread.setDaemon(true);
      return thread;
   });
   private final Path file;

   public RemovalHistoryManager(FireOptimizer plugin) {
      this.plugin = plugin;
      String configured = plugin.getSettings().getString("rollback.history-file", "removal-history.dat");
      String filename = Path.of(configured == null ? "removal-history.dat" : configured).getFileName().toString();
      this.file = plugin.getDataManager().dataDirectory().resolve(filename);
      this.load();
   }

   public synchronized RemovalHistoryManager.Operation create(
      String type, String world, String player, String action, String severity, List<BlockStateRecorder.RecordedBlock> blocks
   ) {
      return new RemovalHistoryManager.Operation(UUID.randomUUID(), System.currentTimeMillis(), type, world, player, action, severity, List.copyOf(blocks));
   }

   public synchronized void save(RemovalHistoryManager.Operation operation) {
      if (!this.canAccept()) {
         throw new IllegalStateException("Removal history writer is full or shutting down.");
      }

      this.operations.put(operation.id(), operation);
      this.trim();
      List<RemovalHistoryManager.Operation> snapshot = List.copyOf(this.operations.values());
      this.writer.execute(() -> this.replace(snapshot));
   }

   public boolean canAccept() {
      return !this.writer.isShutdown() && this.writer.getQueue().remainingCapacity() > 0;
   }

   public synchronized RemovalHistoryManager.Operation get(UUID id) {
      return this.operations.get(id);
   }

   public synchronized List<RemovalHistoryManager.Operation> history() {
      return this.operations.values().stream().sorted(Comparator.comparingLong(RemovalHistoryManager.Operation::createdAt).reversed()).toList();
   }

   private synchronized void trim() {
      int maximum = Math.min(
         1000,
         Math.max(1, this.plugin.getSettings().getInt("rollback.max-history", this.plugin.getSettings().getInt("lag-machine-removal.history-limit", 100)))
      );

      while (this.operations.size() > maximum) {
         UUID oldest = this.operations
            .values()
            .stream()
            .min(Comparator.comparingLong(RemovalHistoryManager.Operation::createdAt))
            .map(RemovalHistoryManager.Operation::id)
            .orElse(null);
         if (oldest == null) {
            return;
         }

         this.operations.remove(oldest);
      }
   }

   private void load() {
      if (Files.isRegularFile(this.file)) {
         Map<UUID, RemovalHistoryManager.MutableOperation> loaded = new LinkedHashMap<>();

         try {
            for (String line : Files.readAllLines(this.file, StandardCharsets.UTF_8)) {
               String[] fields = line.split("\\t", -1);
               if (fields.length != 0) {
                  if (fields[0].equals("R") && fields.length == 8) {
                     UUID id = UUID.fromString(fields[1]);
                     loaded.put(
                        id,
                        new RemovalHistoryManager.MutableOperation(
                           id, Long.parseLong(fields[2]), decode(fields[3]), decode(fields[4]), decode(fields[5]), decode(fields[6]), decode(fields[7])
                        )
                     );
                  } else if (fields[0].equals("B") && fields.length == 9) {
                     UUID id = UUID.fromString(fields[1]);
                     RemovalHistoryManager.MutableOperation operation = loaded.get(id);
                     if (operation != null) {
                        operation.blocks
                           .add(
                              new BlockStateRecorder.RecordedBlock(
                                 fields[2],
                                 Integer.parseInt(fields[3]),
                                 Integer.parseInt(fields[4]),
                                 Integer.parseInt(fields[5]),
                                 fields[6],
                                 decode(fields[7]),
                                 decodeInventory(fields[8])
                              )
                           );
                     }
                  }
               }
            }
         } catch (IOException | IllegalArgumentException exception) {
            this.plugin.getLogger().log(Level.SEVERE, "Could not read removal rollback history.", exception);
         }

         loaded.values().forEach(value -> this.operations.put(value.id, value.toOperation()));
         this.trim();
      }
   }

   private List<String> encode(RemovalHistoryManager.Operation operation) {
      List<String> lines = new ArrayList<>();
      lines.add(
         String.join(
            "\t",
            "R",
            operation.id().toString(),
            Long.toString(operation.createdAt()),
            encode(operation.type()),
            encode(operation.world()),
            encode(operation.player()),
            encode(operation.action()),
            encode(operation.severity())
         )
      );

      for (BlockStateRecorder.RecordedBlock block : operation.blocks()) {
         String inventory = block.inventoryContents()
            .entrySet()
            .stream()
            .map(entry -> entry.getKey() + ":" + entry.getValue())
            .collect(Collectors.joining(","));
         lines.add(
            String.join(
               "\t",
               "B",
               operation.id().toString(),
               block.worldId(),
               Integer.toString(block.x()),
               Integer.toString(block.y()),
               Integer.toString(block.z()),
               block.material(),
               encode(block.blockData()),
               inventory
            )
         );
      }

      return List.copyOf(lines);
   }

   private void replace(List<RemovalHistoryManager.Operation> snapshot) {
      Path temporary = this.file.resolveSibling(this.file.getFileName() + ".tmp");

      try {
         List<String> rows = snapshot.stream().flatMap(operation -> this.encode(operation).stream()).toList();
         Files.createDirectories(this.file.getParent());
         Files.write(temporary, rows, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);

         try {
            Files.move(temporary, this.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
         } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, this.file, StandardCopyOption.REPLACE_EXISTING);
         }
      } catch (IOException exception) {
         this.plugin.getLogger().log(Level.SEVERE, "Could not save removal rollback history.", exception);
      }
   }

   private static String encode(String value) {
      return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
   }

   private static String decode(String value) {
      return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
   }

   private static Map<Integer, String> decodeInventory(String value) {
      Map<Integer, String> result = new LinkedHashMap<>();
      if (value.isBlank()) {
         return result;
      }

      for (String item : value.split(",")) {
         int separator = item.indexOf(58);
         if (separator > 0) {
            result.put(Integer.parseInt(item.substring(0, separator)), item.substring(separator + 1));
         }
      }

      return result;
   }

   @Override
   public void close() {
      this.writer.shutdown();
   }

   private static final class MutableOperation {
      private final UUID id;
      private final long createdAt;
      private final String type;
      private final String world;
      private final String player;
      private final String action;
      private final String severity;
      private final List<BlockStateRecorder.RecordedBlock> blocks = new ArrayList<>();

      private MutableOperation(UUID id, long createdAt, String type, String world, String player, String action, String severity) {
         this.id = id;
         this.createdAt = createdAt;
         this.type = type;
         this.world = world;
         this.player = player;
         this.action = action;
         this.severity = severity;
      }

      private RemovalHistoryManager.Operation toOperation() {
         return new RemovalHistoryManager.Operation(this.id, this.createdAt, this.type, this.world, this.player, this.action, this.severity, this.blocks);
      }
   }

   public record Operation(
      UUID id, long createdAt, String type, String world, String player, String action, String severity, List<BlockStateRecorder.RecordedBlock> blocks
   ) {
      public Operation {
         blocks = List.copyOf(blocks);
      }
   }
}
