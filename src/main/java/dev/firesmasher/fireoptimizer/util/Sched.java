package dev.firesmasher.fireoptimizer.util;

import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/** Scheduler facade: Paper (BukkitScheduler) and Folia (global/region/entity/async schedulers). */
public final class Sched {
   public static final boolean FOLIA = detectFolia();

   /** Paper's Dialog API (1.21.6+). Older servers run without the dialog GUI and the web login. */
   public static final boolean DIALOGS = classExists("io.papermc.paper.dialog.Dialog");

   private static boolean classExists(String name) {
      try {
         Class.forName(name, false, Sched.class.getClassLoader());
         return true;
      } catch (Throwable t) {
         return false;
      }
   }

   private Sched() {
   }

   private static boolean detectFolia() {
      try {
         Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
         return true;
      } catch (ClassNotFoundException e) {
         return false;
      }
   }

   /** Cancellable handle; replacement for BukkitTask. */
   public interface Handle {
      void cancel();

      boolean isCancelled();
   }

   private static final class Bk implements Handle {
      final BukkitTask t;

      Bk(BukkitTask t) {
         this.t = t;
      }

      public void cancel() {
         this.t.cancel();
      }

      public boolean isCancelled() {
         return this.t.isCancelled();
      }
   }

   private static final class Fo implements Handle {
      final io.papermc.paper.threadedregions.scheduler.ScheduledTask t;

      Fo(io.papermc.paper.threadedregions.scheduler.ScheduledTask t) {
         this.t = t;
      }

      public void cancel() {
         this.t.cancel();
      }

      public boolean isCancelled() {
         return this.t.isCancelled();
      }
   }

   private static final Handle NOOP = new Handle() {
      public void cancel() {
      }

      public boolean isCancelled() {
         return true;
      }
   };

   /** Repeating task on the main thread (Paper) or the global region (Folia). Do not touch worlds/entities from it on Folia. */
   public static Handle timer(Plugin p, Runnable r, long delay, long period) {
      if (FOLIA) {
         Runnable safe = guard(p, "Periodic task " + r.getClass().getSimpleName(), r);
         return new Fo(Bukkit.getGlobalRegionScheduler().runAtFixedRate(p, t -> safe.run(), Math.max(1L, delay), Math.max(1L, period)));
      }
      return new Bk(Bukkit.getScheduler().runTaskTimer(p, r, delay, period));
   }

   public static Handle timer(Plugin p, Consumer<Handle> r, long delay, long period) {
      if (FOLIA) {
         return new Fo(Bukkit.getGlobalRegionScheduler().runAtFixedRate(p, t -> r.accept(new Fo(t)), Math.max(1L, delay), Math.max(1L, period)));
      }
      final Bk[] self = new Bk[1];
      self[0] = new Bk(Bukkit.getScheduler().runTaskTimer(p, (Runnable) () -> r.accept(self[0]), delay, period));
      return self[0];
   }

   public static Handle later(Plugin p, Runnable r, long delay) {
      if (FOLIA) {
         return new Fo(Bukkit.getGlobalRegionScheduler().runDelayed(p, t -> r.run(), Math.max(1L, delay)));
      }
      return new Bk(Bukkit.getScheduler().runTaskLater(p, r, delay));
   }

   public static Handle run(Plugin p, Runnable r) {
      if (FOLIA) {
         return new Fo(Bukkit.getGlobalRegionScheduler().run(p, t -> r.run()));
      }
      return new Bk(Bukkit.getScheduler().runTask(p, r));
   }

   public static Handle async(Plugin p, Runnable r) {
      if (FOLIA) {
         return new Fo(Bukkit.getAsyncScheduler().runNow(p, t -> r.run()));
      }
      return new Bk(Bukkit.getScheduler().runTaskAsynchronously(p, r));
   }

   /** Run on the thread owning this chunk. */
   public static void region(Plugin p, World w, int cx, int cz, Runnable r) {
      if (FOLIA) {
         Bukkit.getRegionScheduler().execute(p, w, cx, cz, r);
      } else {
         Bukkit.getScheduler().runTask(p, r);
      }
   }

   public static void region(Plugin p, Location l, Runnable r) {
      if (FOLIA) {
         Bukkit.getRegionScheduler().execute(p, l, r);
      } else {
         Bukkit.getScheduler().runTask(p, r);
      }
   }

   /** Run on the thread owning this entity. Skipped silently if the entity was removed. */
   public static void entity(Plugin p, Entity e, Runnable r) {
      if (FOLIA) {
         e.getScheduler().run(p, t -> r.run(), null);
      } else {
         Bukkit.getScheduler().runTask(p, r);
      }
   }

   /** Repeating task owned by an entity's region (Folia) or main thread (Paper). */
   public static Handle entityTimer(Plugin p, Entity e, Runnable r, long delay, long period) {
      if (FOLIA) {
         io.papermc.paper.threadedregions.scheduler.ScheduledTask st =
            e.getScheduler().runAtFixedRate(p, t -> r.run(), null, Math.max(1L, delay), Math.max(1L, period));
         return st == null ? NOOP : new Fo(st);
      }
      return new Bk(Bukkit.getScheduler().runTaskTimer(p, r, delay, period));
   }

   /**
    * Visit every loaded chunk of a world on the thread that owns it. On Paper this runs inline
    * (caller must already be on the main thread); on Folia each chunk is dispatched to its region.
    */
   public static void forEachLoadedChunk(Plugin p, World w, Consumer<Chunk> c) {
      Chunk[] chunks = FOLIA ? loadedChunksSafe(w) : w.getLoadedChunks();
      for (Chunk ch : chunks) {
         if (FOLIA) {
            int x = ch.getX();
            int z = ch.getZ();
            Bukkit.getRegionScheduler().execute(p, w, x, z, () -> {
               if (w.isChunkLoaded(x, z)) {
                  c.accept(w.getChunkAt(x, z));
               }
            });
         } else {
            c.accept(ch);
         }
      }
   }

   /** Loaded chunks of a world; empty (instead of throwing) when the platform refuses the call from this thread. */
   public static Chunk[] loadedChunks(World w) {
      return loadedChunksSafe(w);
   }

   private static Chunk[] loadedChunksSafe(World w) {
      try {
         return w.getLoadedChunks();
      } catch (Throwable t) {
         return new Chunk[0];
      }
   }

   /** True when the current thread may touch this location's region (always true on Paper main thread). */
   public static boolean owns(Location l) {
      return !FOLIA || Bukkit.isOwnedByCurrentRegion(l);
   }

   /** True when the chunk is loaded and the current thread may read its blocks (Folia: must own the chunk's region). */
   public static boolean readable(World w, int cx, int cz) {
      if (w == null || !w.isChunkLoaded(cx, cz)) {
         return false;
      }

      if (!FOLIA) {
         return true;
      }

      try {
         return Bukkit.isOwnedByCurrentRegion(w, cx, cz);
      } catch (Throwable t) {
         return false;
      }
   }

   public static boolean owns(Entity e) {
      return !FOLIA || Bukkit.isOwnedByCurrentRegion(e);
   }

   private static final java.util.concurrent.atomic.AtomicLong PROBE_MAX = new java.util.concurrent.atomic.AtomicLong();
   private static volatile double[] foliaTps = new double[]{20.0, 20.0, 20.0};
   private static volatile double foliaMspt = 0.0;
   private static Handle probe;
   private static int probeRound;

   /**
    * Folia has no global TPS. Every second this schedules a 1-tick task on up to 12 players' regions and records how late
    * the slowest ran; a region that ticks slower than 50 ms shows up as that delay. Feeds {@link #tps()} and {@link #mspt()}
    * with the WORST probed region, so TPS-based protections still react on Folia.
    */
   public static synchronized void startProbe(Plugin p) {
      if (!FOLIA || probe != null) {
         return;
      }

      probe = timer(p, () -> {
         double maxMs = PROBE_MAX.getAndSet(0L) / 1000.0;
         double instant = maxMs <= 58.0 ? 20.0 : Math.min(20.0, 1000.0 / maxMs);
         double[] c = foliaTps;
         foliaTps = new double[]{c[0] + (instant - c[0]) / 60.0, c[1] + (instant - c[1]) / 300.0, c[2] + (instant - c[2]) / 900.0};
         foliaMspt = maxMs <= 58.0 ? 0.0 : maxMs;
         java.util.List<org.bukkit.entity.Player> players = new java.util.ArrayList<>(Bukkit.getOnlinePlayers());
         int n = Math.min(players.size(), 12);
         for (int i = 0; i < n; i++) {
            org.bukkit.entity.Player pl = players.get((probeRound * 5 + i) % players.size());
            long t0 = System.nanoTime();
            pl.getScheduler().runDelayed(p, t -> PROBE_MAX.accumulateAndGet((System.nanoTime() - t0) / 1000L, Math::max), null, 1L);
         }

         probeRound++;
      }, 20L, 20L);
   }

   public static synchronized void stopProbe() {
      if (probe != null) {
         probe.cancel();
         probe = null;
      }
   }

   /** Server TPS (1m, 5m, 15m). Folia: estimated worst-region TPS from {@link #startProbe}. */
   public static double[] tps() {
      if (FOLIA) {
         return foliaTps;
      }

      try {
         return Bukkit.getTPS();
      } catch (Throwable ignored) {
         return new double[]{20.0, 20.0, 20.0};
      }
   }

   public static double mspt() {
      if (FOLIA) {
         return foliaMspt;
      }

      try {
         return Bukkit.getAverageTickTime();
      } catch (Throwable ignored) {
         return 0.0;
      }
   }

   /** Monotonic tick counter usable from any thread (Folia has no single global tick). */
   public static int tick() {
      if (!FOLIA) {
         return Bukkit.getCurrentTick();
      }
      return (int)(System.currentTimeMillis() / 50L);
   }

   private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

   /** Runs a periodic job; on Folia a failure (e.g. cross-region access) is logged once instead of every run. */
   public static Runnable guard(Plugin p, String name, Runnable r) {
      return () -> {
         try {
            r.run();
         } catch (RuntimeException e) {
            if (!FOLIA) {
               throw e;
            }

            if (WARNED.add(name)) {
               p.getLogger().warning(name + " is limited on Folia: " + e);
            }
         }
      };
   }
}