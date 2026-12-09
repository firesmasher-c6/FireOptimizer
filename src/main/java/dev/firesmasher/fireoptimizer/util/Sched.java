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

   public static boolean owns(Entity e) {
      return !FOLIA || Bukkit.isOwnedByCurrentRegion(e);
   }

   /** Server TPS (1m, 5m, 15m); Folia has no global TPS so a healthy value is reported there. */
   public static double[] tps() {
      if (!FOLIA) {
         try {
            return Bukkit.getTPS();
         } catch (Throwable ignored) {
         }
      }
      return new double[]{20.0, 20.0, 20.0};
   }

   public static double mspt() {
      if (!FOLIA) {
         try {
            return Bukkit.getAverageTickTime();
         } catch (Throwable ignored) {
         }
      }
      return 0.0;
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