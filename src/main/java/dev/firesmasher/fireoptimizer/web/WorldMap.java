package dev.firesmasher.fireoptimizer.web;

import dev.firesmasher.fireoptimizer.FireOptimizer;
import dev.firesmasher.fireoptimizer.util.Sched;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.zip.*;
import org.bukkit.*;
import org.bukkit.block.data.BlockData;

/** Top-down colours of every generated chunk: rendered a few at a time, never generating terrain. */
final class WorldMap {
   record Tile(String world, int x, int z, String rgb, long seq) {}
   private record Job(String world, int x, int z) {}

   private final FireOptimizer plugin;
   private final File file;
   final Map<String, Tile> tiles = new ConcurrentHashMap<>();
   private final Queue<Job> queue = new ConcurrentLinkedQueue<>();
   private final Set<Job> queued = ConcurrentHashMap.newKeySet();
   private final AtomicInteger busy = new AtomicInteger();
   private final AtomicLong seq = new AtomicLong();
   private volatile boolean dirty;

   WorldMap(FireOptimizer plugin) {
      this.plugin = plugin;
      this.file = new File(plugin.getDataFolder(), "web/map.bin");
   }

   private void enqueue(String world, int x, int z) {
      Job j = new Job(world, x, z);
      if (this.queued.add(j)) this.queue.add(j);
   }

   void scanAll() {
      for (World w : Bukkit.getWorlds()) {
         String name = w.getName();
         File root = w.getWorldFolder();
         World.Environment env = w.getEnvironment();
         Sched.async(this.plugin, () -> this.scanRegions(name, root, env));
      }
   }

   private void scanRegions(String world, File root, World.Environment env) {
      File dir = new File(root, env == World.Environment.NETHER ? "DIM-1/region" : env == World.Environment.THE_END ? "DIM1/region" : "region");
      if (!dir.isDirectory()) dir = new File(root, "region");
      File[] files = dir.listFiles((d, n) -> n.matches("r\\.-?\\d+\\.-?\\d+\\.mca"));
      if (files == null) return;
      for (File f : files) {
         String[] p = f.getName().split("\\.");
         int rx = Integer.parseInt(p[1]), rz = Integer.parseInt(p[2]);
         try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
            for (int i = 0; i < 1024; i++) {
               int x = rx * 32 + i % 32, z = rz * 32 + i / 32;
               if (in.readInt() != 0 && !this.tiles.containsKey(world + ":" + x + ":" + z)) this.enqueue(world, x, z);
            }
         } catch (IOException ignored) {
            // A region still being written is picked up by the next scan.
         }
      }
   }

   /** Re-renders what is loaded, which is where builds change. */
   void refreshLoaded() {
      for (World w : Bukkit.getWorlds()) {
         Sched.forEachLoadedChunk(this.plugin, w, c -> this.enqueue(w.getName(), c.getX(), c.getZ()));
      }
   }

   void pump(int count) {
      while (count-- > 0 && this.busy.get() < 32) {
         Job j = this.queue.poll();
         if (j == null) return;
         this.queued.remove(j);
         World w = Bukkit.getWorld(j.world());
         if (w == null) continue;
         this.busy.incrementAndGet();
         w.getChunkAtAsync(j.x(), j.z(), false).whenComplete((chunk, error) -> {
            if (chunk == null) {
               this.busy.decrementAndGet();
               return;
            }
            Sched.region(this.plugin, w, j.x(), j.z(), () -> {
               try {
                  ChunkSnapshot snap = w.getChunkAt(j.x(), j.z()).getChunkSnapshot(true, false, false);
                  int min = w.getMinHeight();
                  boolean nether = w.getEnvironment() == World.Environment.NETHER;
                  Sched.async(this.plugin, () -> this.render(j, snap, min, nether));
               } finally {
                  this.busy.decrementAndGet();
               }
            });
         });
      }
   }

   private void render(Job j, ChunkSnapshot snap, int min, boolean nether) {
      byte[] rgb = new byte[768];
      for (int z = 0; z < 16; z++) {
         int previous = Integer.MIN_VALUE;
         for (int x = 0; x < 16; x++) {
            int y = snap.getHighestBlockYAt(x, z);
            if (nether) {
               // Skip the bedrock roof: first solid block under the first gap.
               y = 120;
               while (y > min && !snap.getBlockType(x, y, z).isAir()) y--;
               while (y > min && snap.getBlockType(x, y, z).isAir()) y--;
            }
            while (y > min && snap.getBlockType(x, y, z).isAir()) y--;
            BlockData data = snap.getBlockData(x, Math.max(min, y), z);
            Color c = data.getMapColor();
            double shade = previous == Integer.MIN_VALUE || y == previous ? 1.0 : y > previous ? 1.15 : 0.82;
            previous = y;
            int i = (z * 16 + x) * 3;
            rgb[i] = (byte) Math.min(255, c.getRed() * shade);
            rgb[i + 1] = (byte) Math.min(255, c.getGreen() * shade);
            rgb[i + 2] = (byte) Math.min(255, c.getBlue() * shade);
         }
      }
      String encoded = Base64.getEncoder().encodeToString(rgb);
      String key = j.world() + ":" + j.x() + ":" + j.z();
      synchronized (this.tiles) {
         Tile old = this.tiles.get(key);
         if (old == null || !old.rgb().equals(encoded)) {
            this.tiles.put(key, new Tile(j.world(), j.x(), j.z(), encoded, this.seq.incrementAndGet()));
            this.dirty = true;
         }
      }
   }

   /** Oldest first, so a session's cursor is just the last sequence number it sent. */
   List<Tile> since(long cursor, int max) {
      synchronized (this.tiles) {
         return this.tiles.values().stream().filter(t -> t.seq() > cursor).sorted(Comparator.comparingLong(Tile::seq)).limit(max).toList();
      }
   }

   int pending() {
      return this.queue.size() + this.busy.get();
   }

   synchronized void save() {
      if (!this.dirty) return;
      this.dirty = false;
      this.file.getParentFile().mkdirs();
      try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(new FileOutputStream(this.file)))) {
         for (Tile t : List.copyOf(this.tiles.values())) {
            out.writeBoolean(true);
            out.writeUTF(t.world());
            out.writeInt(t.x());
            out.writeInt(t.z());
            out.writeUTF(t.rgb());
         }
         out.writeBoolean(false);
      } catch (IOException e) {
         this.plugin.getLogger().warning("Could not save the web map: " + e.getMessage());
      }
   }

   void load() {
      if (!this.file.isFile()) return;
      try (DataInputStream in = new DataInputStream(new GZIPInputStream(new FileInputStream(this.file)))) {
         while (in.readBoolean()) {
            String w = in.readUTF();
            int x = in.readInt(), z = in.readInt();
            this.tiles.put(w + ":" + x + ":" + z, new Tile(w, x, z, in.readUTF(), this.seq.incrementAndGet()));
         }
      } catch (IOException e) {
         this.plugin.getLogger().warning("Could not read the web map: " + e.getMessage());
      }
   }

   void clear() {
      this.queue.clear();
      this.queued.clear();
      this.tiles.clear();
      try {
         Files.deleteIfExists(this.file.toPath());
      } catch (IOException ignored) {
         // Overwritten by the next save.
      }
   }
}
