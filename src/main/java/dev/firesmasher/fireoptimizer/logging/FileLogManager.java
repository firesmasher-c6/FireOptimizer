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

package dev.firesmasher.fireoptimizer.logging;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.SimpleFormatter;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import org.bukkit.configuration.file.FileConfiguration;

/**
 * Minecraft-style file logging: everything the plugin logs goes to logs/latest.log.
 * On startup (and at midnight / when too large) the log is renamed to yyyy-MM-dd-N.log and gzip-compressed.
 */
public final class FileLogManager {
   private static final Pattern ARCHIVE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}-\\d+\\.log(\\.gz)?");
   private static final Pattern COLOR = Pattern.compile("[§&][0-9a-fk-orA-FK-OR]|§x(?:§[0-9a-fA-F]){6}");
   private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

   private final FireOptimizer plugin;
   private final Object lock = new Object();
   private final Formatter messageFormatter = new SimpleFormatter();
   private final Handler handler = new LogHandler();
   private ExecutorService compressor;
   private volatile ThreadPoolExecutor logWriter;
   private BufferedWriter writer;
   private Path directory;
   private Path latest;
   private LocalDate day = LocalDate.now();
   private long size;
   private boolean attached;
   private boolean compress = true;
   private boolean daily = true;
   private int maxFiles = 30;
   private long maxBytes = 10L * 1024L * 1024L;

   public FileLogManager(FireOptimizer plugin) {
      this.plugin = plugin;
   }

   public void start() {
      this.start(true);
   }

   /** Re-reads the settings; keeps appending to the current latest.log instead of archiving it. */
   public void reload() {
      this.stop();
      this.start(false);
   }

   private void start(boolean archiveExisting) {
      synchronized (this.lock) {
         if (this.attached) {
            return;
         }

         FileConfiguration settings = this.plugin.getSettings();
         if (!settings.getBoolean("logging.enabled", true)) {
            return;
         }

         this.compress = settings.getBoolean("logging.compress", true);
         this.daily = settings.getBoolean("logging.rotate-daily", true);
         this.maxFiles = Math.max(0, settings.getInt("logging.max-files", 30));
         this.maxBytes = Math.max(0L, settings.getLong("logging.max-size-mb", 10L)) * 1024L * 1024L;
         this.handler.setLevel(parseLevel(settings.getString("logging.level", "INFO")));
         Path base = this.plugin.getDataFolder().toPath().toAbsolutePath().normalize();
         Path resolved = base.resolve(settings.getString("logging.directory", "logs")).normalize();
         this.directory = resolved.startsWith(base) && !resolved.equals(base) ? resolved : base.resolve("logs");
         this.latest = this.directory.resolve("latest.log");
         this.compressor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "FireOptimizer-LogCompressor");
            thread.setDaemon(true);
            return thread;
         });

         // Log lines are formatted and written on this thread, so logging never blocks the caller (usually the main thread).
         this.logWriter = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>(8192), runnable -> {
            Thread thread = new Thread(runnable, "FireOptimizer-LogWriter");
            thread.setDaemon(true);
            return thread;
         }, new ThreadPoolExecutor.CallerRunsPolicy());

         try {
            Files.createDirectories(this.directory);
            this.compressLeftovers();
            if (archiveExisting) {
               this.rotate(true);
            } else {
               this.open();
            }

            this.plugin.getLogger().addHandler(this.handler);
            this.attached = true;
            this.prune();
         } catch (IOException exception) {
            this.closeWriter();
            this.plugin.getLogger().warning("File logging could not be started: " + exception.getMessage());
         }
      }
   }

   public void stop() {
      ExecutorService executor;
      ThreadPoolExecutor pendingWrites;
      synchronized (this.lock) {
         this.plugin.getLogger().removeHandler(this.handler);
         this.attached = false;
         pendingWrites = this.logWriter;
         this.logWriter = null;
      }

      // Drain queued lines before the file is closed (outside the lock: queued tasks take it).
      if (pendingWrites != null) {
         pendingWrites.shutdown();
         try {
            pendingWrites.awaitTermination(5L, TimeUnit.SECONDS);
         } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
         }
      }

      synchronized (this.lock) {
         this.closeWriter();
         executor = this.compressor;
         this.compressor = null;
      }

      if (executor != null) {
         executor.shutdown();
         try {
            executor.awaitTermination(5L, TimeUnit.SECONDS);
         } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
         }
      }
   }

   private void open() throws IOException {
      this.writer = Files.newBufferedWriter(this.latest, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      this.size = Files.size(this.latest);
      this.day = LocalDate.now();
   }

   private void closeWriter() {
      if (this.writer != null) {
         try {
            this.writer.close();
         } catch (IOException ignored) {
         }

         this.writer = null;
      }
   }

   /** Renames latest.log to yyyy-MM-dd-N.log (dated by when it was written), compresses it, and opens a fresh latest.log. */
   private void rotate(boolean fromStartup) throws IOException {
      this.closeWriter();
      Path pending = null;
      if (Files.isRegularFile(this.latest) && Files.size(this.latest) > 0L) {
         LocalDate date = fromStartup
            ? Files.getLastModifiedTime(this.latest).toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
            : this.day;
         int n = 1;
         Path target;
         do {
            target = this.directory.resolve(date + "-" + n + ".log");
            n++;
         } while (Files.exists(target) || Files.exists(this.directory.resolve(target.getFileName() + ".gz")));

         Files.move(this.latest, target);
         pending = target;
      }

      this.open();
      if (pending != null) {
         this.archive(pending);
      }
   }

   private void archive(Path file) {
      ExecutorService executor = this.compressor;
      if (this.compress && executor != null) {
         try {
            executor.execute(() -> this.compressFile(file));
         } catch (RuntimeException ignored) {
         }
      } else {
         this.prune();
      }
   }

   private void compressLeftovers() {
      try (Stream<Path> files = Files.list(this.directory)) {
         files.filter(path -> {
            String name = path.getFileName().toString();
            return this.compress && ARCHIVE.matcher(name).matches() && name.endsWith(".log");
         }).forEach(this::archive);
      } catch (IOException ignored) {
      }
   }

   private void compressFile(Path file) {
      Path target = file.resolveSibling(file.getFileName() + ".gz");
      try (InputStream in = Files.newInputStream(file); OutputStream out = new GZIPOutputStream(Files.newOutputStream(target))) {
         in.transferTo(out);
      } catch (IOException exception) {
         this.plugin.getLogger().warning("Could not compress log " + file.getFileName() + ": " + exception.getMessage());
         return;
      }

      try {
         Files.deleteIfExists(file);
      } catch (IOException ignored) {
      }

      this.prune();
   }

   private void prune() {
      if (this.maxFiles <= 0 || this.directory == null) {
         return;
      }

      try (Stream<Path> files = Files.list(this.directory)) {
         List<Path> archives = new ArrayList<>(files.filter(path -> ARCHIVE.matcher(path.getFileName().toString()).matches()).toList());
         archives.sort(Comparator.comparingLong((Path path) -> path.toFile().lastModified()).reversed());
         for (int i = this.maxFiles; i < archives.size(); i++) {
            Files.deleteIfExists(archives.get(i));
         }
      } catch (IOException ignored) {
      }
   }

   private String format(LogRecord record, String threadName) {
      StringBuilder line = new StringBuilder();
      String level = switch (record.getLevel().getName()) {
         case "SEVERE" -> "ERROR";
         case "WARNING" -> "WARN";
         default -> record.getLevel().getName();
      };
      line.append('[').append(TIME.format(LocalTime.ofInstant(Instant.ofEpochMilli(record.getMillis()), ZoneId.systemDefault()))).append("] [");
      line.append(threadName).append('/').append(level).append("]: ");
      line.append(COLOR.matcher(this.messageFormatter.formatMessage(record)).replaceAll(""));
      line.append(System.lineSeparator());
      Throwable thrown = record.getThrown();
      if (thrown != null) {
         StringWriter trace = new StringWriter();
         thrown.printStackTrace(new PrintWriter(trace));
         line.append(trace);
      }

      return line.toString();
   }

   private void write(LogRecord record, String threadName, ThreadPoolExecutor executor) {
      synchronized (this.lock) {
         if (this.writer == null) {
            return;
         }

         try {
            if (this.daily && !LocalDate.now().equals(this.day) || this.maxBytes > 0L && this.size >= this.maxBytes) {
               this.rotate(false);
            }

            String text = this.format(record, threadName);
            this.writer.write(text);
            if (executor.getQueue().isEmpty()) {
               this.writer.flush();
            }

            this.size = this.size + text.getBytes(StandardCharsets.UTF_8).length;
         } catch (IOException exception) {
            this.closeWriter();
         }
      }
   }

   private static Level parseLevel(String name) {
      try {
         return Level.parse(name.trim().toUpperCase());
      } catch (IllegalArgumentException | NullPointerException exception) {
         return Level.INFO;
      }
   }

   private final class LogHandler extends Handler {
      @Override
      public void publish(LogRecord record) {
         if (record == null || !this.isLoggable(record)) {
            return;
         }

         ThreadPoolExecutor executor = FileLogManager.this.logWriter;
         if (executor == null) {
            return;
         }

         String threadName = Thread.currentThread().getName();
         try {
            executor.execute(() -> FileLogManager.this.write(record, threadName, executor));
         } catch (RejectedExecutionException ignored) {
            // shutting down
         }
      }

      @Override
      public void flush() {
         synchronized (FileLogManager.this.lock) {
            if (FileLogManager.this.writer != null) {
               try {
                  FileLogManager.this.writer.flush();
               } catch (IOException ignored) {
               }
            }
         }
      }

      @Override
      public void close() {
      }
   }
}
