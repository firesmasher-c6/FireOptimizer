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

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class StatisticsManager {
   private final Map<StatisticsManager.EventType, Long> counters = new EnumMap<>(StatisticsManager.EventType.class);
   private final Map<UUID, Long> sessionStarts = new ConcurrentHashMap<>();
   private long performanceSamples;
   private long playerSessionMillis;

   public void record(StatisticsManager.EventType type) {
      this.counters.merge(type, 1L, Long::sum);
   }

   public long get(StatisticsManager.EventType type) {
      return this.counters.getOrDefault(type, 0L);
   }

   public Map<StatisticsManager.EventType, Long> snapshot() {
      return Map.copyOf(this.counters);
   }

   public void reset() {
      this.counters.clear();
      this.performanceSamples = 0L;
      this.playerSessionMillis = 0L;
      this.sessionStarts.clear();
   }

   public void recordSample() {
      this.performanceSamples++;
   }

   public long performanceSamples() {
      return this.performanceSamples;
   }

   public long redstoneUpdates() {
      return this.get(StatisticsManager.EventType.REDSTONE_UPDATE);
   }

   public void recordItemSpawn() {
      this.record(StatisticsManager.EventType.ITEM_SPAWN);
   }

   public void recordRedstone() {
      this.record(StatisticsManager.EventType.REDSTONE_UPDATE);
   }

   public void recordChunk(boolean loaded) {
      this.record(loaded ? StatisticsManager.EventType.CHUNK_LOAD : StatisticsManager.EventType.CHUNK_UNLOAD);
   }

   public void recordSpawnBlocked() {
      this.record(StatisticsManager.EventType.ENTITY_SPAWN_BLOCKED);
   }

   public void recordHopperBlocked() {
      this.record(StatisticsManager.EventType.HOPPER_TRANSFER_BLOCKED);
   }

   public void recordPhysicsBlocked() {
      this.record(StatisticsManager.EventType.PHYSICS_UPDATE_BLOCKED);
   }

   public void recordWorldLoad() {
      this.record(StatisticsManager.EventType.WORLD_LOAD);
   }

   public void recordWorldUnload() {
      this.record(StatisticsManager.EventType.WORLD_UNLOAD);
   }

   public void playerJoined(UUID player) {
      this.sessionStarts.put(player, System.currentTimeMillis());
      this.record(StatisticsManager.EventType.PLAYER_JOIN);
   }

   public void playerQuit(UUID player) {
      Long started = this.sessionStarts.remove(player);
      if (started != null) {
         this.playerSessionMillis = this.playerSessionMillis + Math.max(0L, System.currentTimeMillis() - started);
      }

      this.record(StatisticsManager.EventType.PLAYER_QUIT);
   }

   public long playerSessionMillis() {
      return this.playerSessionMillis;
   }

   public enum EventType {
      REDSTONE_UPDATE,
      HOPPER_TRANSFER,
      ITEM_SPAWN,
      CHUNK_LOAD,
      CHUNK_UNLOAD,
      ENTITY_SPAWN_BLOCKED,
      HOPPER_TRANSFER_BLOCKED,
      PHYSICS_UPDATE_BLOCKED,
      WORLD_LOAD,
      WORLD_UNLOAD,
      PLAYER_JOIN,
      PLAYER_QUIT;
   }
}
