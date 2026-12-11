/*
 * ============================================================================
 *  GNU General Public License v3 (GPLv3)
 * ============================================================================
 *
 *  FireOptimizer  - FireSmasher (firesmasher-c6)
 *  KZOPTIMIZER    - Kaizen (arthurcpvp-tech)
 *  Full version  : 1.1.1+1.1.3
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
 * ============================================================================
 */

package dev.firesmasher.fireoptimizer;

import dev.firesmasher.fireoptimizer.analysis.ServerLoadAnalyzer;
import dev.firesmasher.fireoptimizer.command.OptimizationCommand;
import dev.firesmasher.fireoptimizer.command.OptimizationTabCompleter;
import dev.firesmasher.fireoptimizer.freeze.FreezeManager;
import dev.firesmasher.fireoptimizer.governor.ChunkGovernor;
import dev.firesmasher.fireoptimizer.governor.EntityGovernor;
import dev.firesmasher.fireoptimizer.listener.BlockActivityListener;
import dev.firesmasher.fireoptimizer.listener.ChunkListener;
import dev.firesmasher.fireoptimizer.listener.EntityListener;
import dev.firesmasher.fireoptimizer.listener.ExtraActivityListener;
import dev.firesmasher.fireoptimizer.listener.FreezeListener;
import dev.firesmasher.fireoptimizer.listener.PlayerListener;
import dev.firesmasher.fireoptimizer.listener.RedstoneControlListener;
import dev.firesmasher.fireoptimizer.listener.RedstoneListener;
import dev.firesmasher.fireoptimizer.listener.WorldListener;
import dev.firesmasher.fireoptimizer.manager.AutoOptimizationManager;
import dev.firesmasher.fireoptimizer.manager.ChunkManager;
import dev.firesmasher.fireoptimizer.logging.FileLogManager;
import dev.firesmasher.fireoptimizer.manager.DiscordBotManager;
import dev.firesmasher.fireoptimizer.manager.EntityManager;
import dev.firesmasher.fireoptimizer.manager.GUIManager;
import dev.firesmasher.fireoptimizer.manager.LagDetectionManager;
import dev.firesmasher.fireoptimizer.manager.MemoryManager;
import dev.firesmasher.fireoptimizer.manager.MessageManager;
import dev.firesmasher.fireoptimizer.manager.OptimizationManager;
import dev.firesmasher.fireoptimizer.manager.PerformanceManager;
import dev.firesmasher.fireoptimizer.manager.RedstoneManager;
import dev.firesmasher.fireoptimizer.manager.TaskManager;
import dev.firesmasher.fireoptimizer.manager.WarningManager;
import dev.firesmasher.fireoptimizer.manager.WorldManager;
import dev.firesmasher.fireoptimizer.notification.AdminNotification;
import dev.firesmasher.fireoptimizer.notification.SoundNotificationManager;
import dev.firesmasher.fireoptimizer.optimizer.ChunkOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.EntityOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.HopperOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.ItemOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.MemoryOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.MobOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.RedstoneOptimizer;
import dev.firesmasher.fireoptimizer.optimizer.WorldOptimizer;
import dev.firesmasher.fireoptimizer.profiler.PerformanceProfiler;
import dev.firesmasher.fireoptimizer.protection.ProtectionManager;
import dev.firesmasher.fireoptimizer.storage.DataManager;
import dev.firesmasher.fireoptimizer.storage.StatisticsManager;
import dev.firesmasher.fireoptimizer.util.LoggerUtils;
import dev.firesmasher.fireoptimizer.features.FireFeatures;
import java.util.Map;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class FireOptimizer extends JavaPlugin {
   private DataManager dataManager;
   private MessageManager messageManager;
   private StatisticsManager statisticsManager;
   private PerformanceManager performanceManager;
   private MemoryManager memoryManager;
   private EntityManager entityManager;
   private ChunkManager chunkManager;
   private RedstoneManager redstoneManager;
   private LagDetectionManager lagDetectionManager;
   private AutoOptimizationManager autoOptimizationManager;
   private OptimizationManager optimizationManager;
   private WorldManager worldManager;
   private TaskManager taskManager;
   private LoggerUtils loggerUtils;
   private AdminNotification adminNotification;
   private SoundNotificationManager soundNotificationManager;
   private GUIManager guiManager;
   private PerformanceProfiler performanceProfiler;
   private ServerLoadAnalyzer serverLoadAnalyzer;
   private EntityGovernor entityGovernor;
   private ChunkGovernor chunkGovernor;
   private ProtectionManager protectionManager;
   private DiscordBotManager discordBotManager;
   private FileLogManager fileLogManager;
   private WarningManager warningManager;
   private FreezeManager freezeManager;
   private EntityOptimizer entityOptimizer;
   private MobOptimizer mobOptimizer;
   private ChunkOptimizer chunkOptimizer;
   private MemoryOptimizer memoryOptimizer;
   private RedstoneOptimizer redstoneOptimizer;
   private HopperOptimizer hopperOptimizer;
   private ItemOptimizer itemOptimizer;
   private WorldOptimizer worldOptimizer;
   private FireFeatures features;

   public void onEnable() {
      this.dataManager = new DataManager(this);
      this.loggerUtils = new LoggerUtils(this);
      this.dataManager.createDefaults();
      this.dataManager.loadAll();
      this.fileLogManager = new FileLogManager(this);
      this.fileLogManager.start();
      this.messageManager = new MessageManager(this);
      this.initializeRuntime();
      this.registerListeners();
      this.registerCommands();
      this.taskManager.start();
      dev.firesmasher.fireoptimizer.util.Sched.startProbe(this);
      this.discordBotManager.start();
      this.features = new FireFeatures(this);
      this.features.enable();
      if (this.webSessions != null) {
         this.webSessions.start();
      }

      if (this.getConfiguration("config.yml").getBoolean("general.startup-summary", true)) {
         this.loggerUtils.info("FireOptimizer " + this.getPluginMeta().getVersion() + " by firesmasher enabled (based on KZOptimizer by KAIZEN, now an independent codebase).");
      }
   }

   public void onDisable() {
      dev.firesmasher.fireoptimizer.util.Sched.stopProbe();
      if (this.webSessions != null) {
         this.webSessions.shutdown();
      }

      if (this.features != null) {
         this.features.disable();
      }

      if (this.taskManager != null) {
         this.taskManager.stop();
      }

      if (this.discordBotManager != null) {
         this.discordBotManager.shutdown();
      }

      if (this.freezeManager != null) {
         this.freezeManager.flush();
      }

      if (this.warningManager != null) {
         this.warningManager.stop();
      }

      if (this.dataManager != null) {
         this.dataManager.clear();
      }

      if (this.loggerUtils != null) {
         this.loggerUtils.info("FireOptimizer disabled.");
      }

      if (this.fileLogManager != null) {
         this.fileLogManager.stop();
      }
   }

   private void initializeRuntime() {
      if (this.statisticsManager == null) {
         this.statisticsManager = new StatisticsManager();
      }

      this.entityManager = new EntityManager(this);
      this.chunkManager = new ChunkManager(this);
      this.redstoneManager = new RedstoneManager(this);
      this.performanceManager = new PerformanceManager(this);
      this.memoryManager = new MemoryManager(this);
      this.lagDetectionManager = new LagDetectionManager(this);
      this.autoOptimizationManager = new AutoOptimizationManager(this);
      this.optimizationManager = new OptimizationManager(this);
      this.worldManager = new WorldManager(this.entityManager, this.chunkManager);
      this.discordBotManager = new DiscordBotManager(this);
      if (this.warningManager == null) {
         // Kept across reload so block owners and warnings are not lost.
         this.warningManager = new WarningManager(this);
         this.warningManager.load();
         this.warningManager.start();
      }

      if (this.freezeManager == null) {
         // Kept across /fireoptimizer reload so a reload does not silently unfreeze every machine.
         this.freezeManager = new FreezeManager(this);
         this.freezeManager.load();
      }

      this.soundNotificationManager = new SoundNotificationManager(this);
      this.adminNotification = new AdminNotification(this, this.soundNotificationManager);
      this.mobOptimizer = new MobOptimizer(this);
      this.entityOptimizer = new EntityOptimizer(this, this.mobOptimizer);
      this.chunkOptimizer = new ChunkOptimizer(this);
      this.memoryOptimizer = new MemoryOptimizer(this);
      this.redstoneOptimizer = new RedstoneOptimizer(this);
      this.hopperOptimizer = new HopperOptimizer(this);
      this.itemOptimizer = new ItemOptimizer(this);
      this.worldOptimizer = new WorldOptimizer(this);
      this.taskManager = new TaskManager(this);
      this.guiManager = dev.firesmasher.fireoptimizer.util.Sched.DIALOGS ? new GUIManager(this) : null;
      this.performanceProfiler = new PerformanceProfiler(this);
      this.serverLoadAnalyzer = new ServerLoadAnalyzer(this);
      this.entityGovernor = new EntityGovernor(this);
      this.chunkGovernor = new ChunkGovernor(this);
      this.protectionManager = new ProtectionManager(this);
   }

   private void registerListeners() {
      Bukkit.getPluginManager().registerEvents(new EntityListener(this), this);
      Bukkit.getPluginManager().registerEvents(new ChunkListener(this), this);
      Bukkit.getPluginManager().registerEvents(new BlockActivityListener(this), this);
      Bukkit.getPluginManager().registerEvents(new ExtraActivityListener(this), this);
      Bukkit.getPluginManager().registerEvents(new WorldListener(this), this);
      Bukkit.getPluginManager().registerEvents(new RedstoneControlListener(this), this);
      Bukkit.getPluginManager().registerEvents(new RedstoneListener(this), this);
      Bukkit.getPluginManager().registerEvents(new FreezeListener(this), this);
      Bukkit.getPluginManager().registerEvents(new PlayerListener(this), this);
   }

   private void registerCommands() {
      PluginCommand command = this.getCommand("fireoptimizer");
      if (command == null) {
         throw new IllegalStateException("Command fireoptimizer is missing from plugin.yml.");
      }

      command.setExecutor(new OptimizationCommand(this));
      command.setTabCompleter(new OptimizationTabCompleter(this));
   }

   public void reloadPlugin() {
      if (this.discordBotManager != null) {
         this.discordBotManager.shutdown();
      }

      this.messageManager.reload();
      this.dataManager.loadAll();
      if (this.fileLogManager != null) {
         this.fileLogManager.reload();
      }

      if (this.taskManager != null) {
         this.taskManager.stop();
      }

      this.initializeRuntime();
      if (this.freezeManager != null) {
         this.freezeManager.load();
      }

      this.taskManager.start();
      this.discordBotManager.start();
      if (this.features != null) {
         this.features.reload();
      }

      this.getLogger().info("Configuration and the language file reloaded.");
   }

   private final dev.firesmasher.fireoptimizer.cases.CaseRecorder caseRecorder = new dev.firesmasher.fireoptimizer.cases.CaseRecorder(this);

   public dev.firesmasher.fireoptimizer.cases.CaseRecorder getCaseRecorder() {
      return this.caseRecorder;
   }

   private final dev.firesmasher.fireoptimizer.web.WebSessions webSessions = dev.firesmasher.fireoptimizer.util.Sched.DIALOGS ? new dev.firesmasher.fireoptimizer.web.WebSessions(this) : null;

   public dev.firesmasher.fireoptimizer.web.WebSessions getWebSessions() {
      return this.webSessions;
   }

   public FireFeatures getFeatures() {
      return this.features;
   }

   public FileConfiguration getConfiguration(String name) {
      return this.dataManager.get(name);
   }

   public FileConfiguration getSettings() {
      return this.getConfiguration("config.yml");
   }

   public String getPrefix() {
      return (String)MiniMessage.miniMessage().serialize(this.messageManager.component("prefix", Map.of()));
   }

   public DataManager getDataManager() {
      return this.dataManager;
   }

   public MessageManager getMessageManager() {
      return this.messageManager;
   }

   public StatisticsManager getStatisticsManager() {
      return this.statisticsManager;
   }

   public PerformanceManager getPerformanceManager() {
      return this.performanceManager;
   }

   public MemoryManager getMemoryManager() {
      return this.memoryManager;
   }

   public EntityManager getEntityManager() {
      return this.entityManager;
   }

   public ChunkManager getChunkManager() {
      return this.chunkManager;
   }

   public RedstoneManager getRedstoneManager() {
      return this.redstoneManager;
   }

   public LagDetectionManager getLagDetectionManager() {
      return this.lagDetectionManager;
   }

   public AutoOptimizationManager getAutoOptimizationManager() {
      return this.autoOptimizationManager;
   }

   public OptimizationManager getOptimizationManager() {
      return this.optimizationManager;
   }

   public WorldManager getWorldManager() {
      return this.worldManager;
   }

   public TaskManager getTaskManager() {
      return this.taskManager;
   }

   public AdminNotification getAdminNotification() {
      return this.adminNotification;
   }

   public SoundNotificationManager getSoundNotificationManager() {
      return this.soundNotificationManager;
   }

   public GUIManager getGuiManager() {
      return this.guiManager;
   }

   public PerformanceProfiler getPerformanceProfiler() {
      return this.performanceProfiler;
   }

   public ServerLoadAnalyzer getServerLoadAnalyzer() {
      return this.serverLoadAnalyzer;
   }

   public EntityGovernor getEntityGovernor() {
      return this.entityGovernor;
   }

   public ChunkGovernor getChunkGovernor() {
      return this.chunkGovernor;
   }

   public ProtectionManager getProtectionManager() {
      return this.protectionManager;
   }

   public FileLogManager getFileLogManager() {
      return this.fileLogManager;
   }

   public DiscordBotManager getDiscordBotManager() {
      return this.discordBotManager;
   }

   public WarningManager getWarningManager() {
      return this.warningManager;
   }

   public FreezeManager getFreezeManager() {
      return this.freezeManager;
   }

   public EntityOptimizer getEntityOptimizer() {
      return this.entityOptimizer;
   }

   public MobOptimizer getMobOptimizer() {
      return this.mobOptimizer;
   }

   public ChunkOptimizer getChunkOptimizer() {
      return this.chunkOptimizer;
   }

   public MemoryOptimizer getMemoryOptimizer() {
      return this.memoryOptimizer;
   }

   public RedstoneOptimizer getRedstoneOptimizer() {
      return this.redstoneOptimizer;
   }

   public HopperOptimizer getHopperOptimizer() {
      return this.hopperOptimizer;
   }

   public ItemOptimizer getItemOptimizer() {
      return this.itemOptimizer;
   }

   public WorldOptimizer getWorldOptimizer() {
      return this.worldOptimizer;
   }
}
