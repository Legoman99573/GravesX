package com.ranull.graves;

import dev.cwhead.GravesX.api.provider.RegisterGraveProviders;
import dev.cwhead.GravesX.exception.GravesXMethodNotSupportedException;
import dev.cwhead.GravesX.listener.BlockEntityExplodeListener;
import dev.cwhead.GravesX.listener.PlayerLocaleChangeListener;
import me.croabeast.scheduler.GlobalScheduler;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.command.GravesTabCompleter;
import com.ranull.graves.compatibility.*;
import com.ranull.graves.listener.*;
import com.ranull.graves.manager.*;
import com.ranull.graves.type.Grave;
import com.ranull.graves.util.*;
import dev.cwhead.GravesX.addon.GravesXAddon;
import dev.cwhead.GravesX.command.GxModulesCommand;
import dev.cwhead.GravesX.debug.KeepInventoryDetector;
import dev.cwhead.GravesX.debug.LateEnableHook;
import dev.cwhead.GravesX.listener.PlayerAfterRespawnListener;
import dev.cwhead.GravesX.manager.*;
import dev.cwhead.GravesX.module.GravesXModuleController;
import dev.cwhead.GravesX.module.listener.DependencyEnableListener;
import dev.cwhead.GravesX.module.util.LibbyImporter;
import dev.cwhead.GravesX.module.ModuleManager;
import dev.cwhead.GravesX.module.util.ModuleInfo;
import dev.cwhead.GravesX.util.LibraryLoaderUtil;
import dev.cwhead.GravesX.util.MclogsUtil;
import dev.cwhead.GravesX.util.PastebinUtil;
import dev.cwhead.GravesX.util.ToptalUtil;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.io.*;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicBoolean;

public class Graves extends JavaPlugin {
    private VersionManager versionManager;
    private IntegrationManager integrationManager;
    private CacheManager cacheManager;
    private DataManager dataManager;
    private ImportManager importManager;
    private BlockManager blockManager;
    private ItemStackManager itemStackManager;
    private EntityDataManager entityDataManager;
    private HologramManager hologramManager;
    private GUIManager guiManager;
    private EntityManager entityManager;
    private RecipeManager recipeManager;
    private LocationManager locationManager;
    private SafeLocationManager safeLocationManager;
    private GraveManager graveManager;
    private ParticleManager particleManager;
    private DebugManager debugManager;
    private PermissionManager permissionManager;
    private ConfigManager configManager;
    private LanguageManager languageManager;
    private ChunkManager chunkManager;
    private Compatibility compatibility;
    private FileConfiguration fileConfiguration;
    private boolean isDevelopmentBuild = false;
    private boolean isOutdatedBuild = false;
    private boolean isUnknownBuild = false;
    private SchedulerManager graveScheduler;
    private dev.cwhead.GravesX.proxy.ProxyBridge proxyBridge;
    private ModuleManager moduleManager;
    private boolean deferModuleLoad;
    private ArmorStandManager armorStandManager;
    private TextDisplayManager textDisplayManager;

    private final AtomicBoolean reloading = new AtomicBoolean(false);
    private final AtomicBoolean normalDisable = new AtomicBoolean(false);
    private final AtomicBoolean shutdownTasksRan = new AtomicBoolean(false);

    @Override
    public void onLoad() {
        graveScheduler = new SchedulerManager(this);
        debugManager = new DebugManager(this);
        configManager = new ConfigManager(this);

        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
                getLogger().severe(
                        "GravesX does not have permission to create or access the plugin data folder " + getDataFolder().getAbsolutePath() + ". Ensure the server process user has read/write access to this folder. If you're on Linux, you may need to adjust ownership/permissions (chown/chmod). If you're on Windows, ensure the account running the server has Modify permission."
                );
            }
        } catch (SecurityException e) {
            getLogger().severe("GravesX does not have permission to create or access the plugin data folder " + getDataFolder().getAbsolutePath() + ". Ensure the server process user has read/write access to this folder.");
            logStackTrace(e);
        }

        File pluginsDir = getDataFolder().getParentFile();
        File gravesDirectory = new File(pluginsDir, "Graves");
        File newGravesDirectory = new File(pluginsDir, "GravesX");

        if (gravesDirectory.exists() && gravesDirectory.isDirectory()) {
            getLogger().warning("Your server has legacy version of Graves. Migrating the folder to GravesX for you.");
            try {
                if (gravesDirectory.renameTo(newGravesDirectory)) {
                    getLogger().info("Successfully renamed legacy folder Graves to GravesX.");
                } else {
                    getLogger().severe(
                            "Failed to rename legacy folder Graves to GravesX. Ensure GravesX has permission to rename the folder, and that the destination doesn't already exist."
                    );
                }
            } catch (SecurityException e) {
                getLogger().severe("GravesX does not have permission to rename the legacy folder. Ensure the server process user has Modify/write permission from " + gravesDirectory.getAbsolutePath() + " to " + newGravesDirectory.getAbsolutePath());
                logStackTrace(e);
            }
        }

        try {
            if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
                getLogger().severe(
                        "GravesX does not have permission to create or access the plugin data folder after migration of " + getDataFolder().getAbsolutePath() + ". Ensure the server process user has read/write access to this folder."
                );
            }
        } catch (SecurityException e) {
            getLogger().severe("GravesX does not have permission to create or access the plugin data folder after migration: " + getDataFolder().getAbsolutePath());
            logStackTrace(e);
        }

        if (configManager == null) {
            configManager = new ConfigManager(this);
        }

        configManager.ensureDefaultsExist();

        GravesXAddon.ensureAddonRoot(this);

        integrationManager = new IntegrationManager(this);
        this.moduleManager = new ModuleManager(this);
        this.moduleManager.setLibraryImporter(new LibbyImporter(this));
        moduleManager.enableAll(GravesXModuleController.LoadPhase.STARTUP);

        deferModuleLoad = moduleManager.shouldDeferLoadOnExternalPlugins();

        if (!deferModuleLoad) {
            moduleManager.loadAll();
        }
    }

    @Override
    public void onEnable() {
        graveScheduler = new SchedulerManager(this);
        debugManager = new DebugManager(this);

        if (configManager == null) {
            configManager = new dev.cwhead.GravesX.manager.ConfigManager(this);
        }

        configManager.ensureDefaultsExist();
        configManager.updateIfNeeded(isPluginDevelopmentBuild());

        configManager.reload();
        getLanguageManager();
        loadLibraries();

        versionManager = new VersionManager();

        integrationManager.load();
        integrationManager.loadNoReload();

        dataManager = new DataManager(this);
        cacheManager = new CacheManager(this);
        dataManager.startLoading();
        importManager = new ImportManager(this);
        blockManager = new BlockManager(this);
        itemStackManager = new ItemStackManager(this);
        entityDataManager = new EntityDataManager(this);
        hologramManager = new HologramManager(this);
        guiManager = new GUIManager(this);
        entityManager = new EntityManager(this);
        locationManager = new LocationManager(this);
        safeLocationManager = new SafeLocationManager(this);
        graveManager = new GraveManager(this);
        particleManager = new ParticleManager(this);
        permissionManager = new PermissionManager(this);
        chunkManager = new ChunkManager(this);

        getLogger().info("[Modules] Loading GravesX Modules...");

        if (moduleManager == null) {
            moduleManager = new ModuleManager(this);
            moduleManager.setLibraryImporter(new LibbyImporter(this));
            deferModuleLoad = moduleManager.shouldDeferLoadOnExternalPlugins();
        }

        List<ModuleInfo> detected = moduleManager.detectModules();
        if (detected.isEmpty()) {
            getLogger().info("[Modules] Detected 0 module(s).");
        } else {
            getLogger().info("[Modules] Detected " + detected.size() + " module(s):");
            for (ModuleInfo mi : detected) {
                int libs = (mi.libraries() == null) ? 0 : mi.libraries().size();
                getLogger().info("[Modules] - " + mi.name()
                        + " v" + mi.version()
                        + " (load=" + mi.loadPhase()
                        + ", folia=" + mi.supportsFolia()
                        + ", libs=" + libs + ")");
            }
        }

        if (deferModuleLoad) {
            moduleManager.loadAll();
        }

        if (versionManager.isHasTextDisplays()) {
            textDisplayManager = new TextDisplayManager(this);
            armorStandManager = new ArmorStandManager(this);
        } else {
            armorStandManager = new ArmorStandManager(this);
        }

        moduleManager.enableAll(GravesXModuleController.LoadPhase.STARTUP);

        DependencyEnableListener depListener = new DependencyEnableListener(moduleManager);
        getServer().getPluginManager().registerEvents(depListener, this);
        getSchedulerManager().runTask(moduleManager::tryEnablePending);

        registerCommands();
        registerListeners();
        registerRecipes();
        loadProxyBridge();
        saveTextFiles();

        getSchedulerManager().runTaskLater(() -> {
            KeepInventoryDetector.install(this);
            KeepInventoryDetector.logWorldsWithGameruleKeepInventoryTrue(this);
        }, 1L);

        getServer().getPluginManager().registerEvents(new LateEnableHook(), this);

        if (getConfig().getBoolean("settings.metrics.enabled", true)) {
            getLogger().info("Loading bStats Metrics Manager...");

            MetricsManager metricsManager = new MetricsManager(this);
            metricsManager.registerMetrics();
            metricsManager.registerMetricsLegacy();
        } else {
            getLogger().warning("Metrics has been disabled. Metrics will not be sent to bStats.");
        }

        moduleManager.enableAll(GravesXModuleController.LoadPhase.POSTWORLD);
        moduleManager.tryEnablePending();

        getSchedulerManager().runTask(() -> {
            compatibilityChecker();
            updateChecker();
            getConfigManager().updateIfNeeded(isPluginDevelopmentBuild());
            RegisterSoftCrashHandler();

            moduleManager.enableAll(GravesXModuleController.LoadPhase.COMPLETED);
            moduleManager.tryEnablePending();
        });
    }

    @Override
    public void onDisable() {
        normalDisable.set(true);
        if (moduleManager != null) {
            getLogger().info("[Modules] Disabling modules...");
            moduleManager.disableAll();
            getLogger().info("[Modules] All modules have been disabled. Running remaining shutdown tasks.");
        }
        runShutdownTasks();
    }

    private void RegisterSoftCrashHandler() {
        getLogger().info("Registering Soft Crash Handler...");
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                // JVM shutdown hooks run on both crash and graceful stop.
                // If Bukkit already triggered onDisable, skip duplicate shutdown work.
                if (normalDisable.get() || shutdownTasksRan.get()) {
                    return;
                }
                getLogger().severe("GravesX detected server went into a crashed state...");
                runShutdownTasks();
            }));
            getLogger().info("Registered Soft Crash Handler. Server will handle crashes in a separate thread. This does not work on hard crashes.");
        } catch (Exception e) {
            getLogger().severe("Failed to Register Soft Crash Handler. Server will not listen to soft crashed states in a separate thread.");
        }
    }

    private void loadProxyBridge() {
        if (proxyBridge != null) {
            proxyBridge.disable();
            proxyBridge = null;
        }

        if (getConfig().getBoolean("settings.integration.proxy.enabled", true)) {
            proxyBridge = new dev.cwhead.GravesX.proxy.ProxyBridge(this);
            proxyBridge.enable();
        }
    }

    /**
     * Returns the Velocity/BungeeCord proxy bridge, or null if proxy support is disabled.
     *
     * @return the proxy bridge, or null.
     */
    public dev.cwhead.GravesX.proxy.ProxyBridge getProxyBridge() {
        return proxyBridge;
    }

    private void runShutdownTasks() {
        if (!shutdownTasksRan.compareAndSet(false, true)) {
            debugMessage("Skipping duplicate shutdown task execution.", 1);
            return;
        }

        if (proxyBridge != null) {
            proxyBridge.disable();
        }

        if (dataManager != null) {
            getLogger().info("Waiting for pending grave database writes to finish...");
            boolean drained = dataManager.awaitPendingWrites(10_000L);
            if (drained) {
                getLogger().info("All pending database writes completed.");
            } else {
                getLogger().severe("Timed out waiting for " + dataManager.getPendingWriteCount() + " database write(s) to finish. Some grave data may not be saved. If this happens regularly, your database may be unreachable, experiencing high latency, or unable to sustain the required write speeds.");
            }
        }

        getLogger().info("Saving Grave inventories before shutting down...");
        for (Grave grave : getCacheManager().gravesToFlush()) {
            try {
                getDataManager().updateGraveMainThread(grave, "inventory",
                        InventoryUtil.inventoryToString(grave.getInventory(), this));
                debugMessage("Saved inventory for grave UUID " + grave.getUUID() + " successfully", 2);
            } catch (Exception e) {
                getLogger().severe("Failed to save grave " + grave.getUUID() + " on shutdown: " + e.getMessage());
                logStackTrace(e);
            }
        }

        getLogger().info("Grave inventories saved.");

        if (cacheManager != null) {
            try {
                getLogger().info("Clearing temporary GravesX cache...");
                cacheManager.shutdown();
            } catch (Throwable t) {
                getLogger().severe("Failed to clear GravesX cache during shutdown.");
                logStackTrace(t);
            }
        }

        getLogger().info("Shutting Down GravesX...");
        getLogger().info("Unloading and Shutting Down DataManager...");
        try {
            if (dataManager != null) {
                dataManager.closeConnection();
                getLogger().info("Unloaded DataManager Successfully.");
            }
        } catch (Exception e) {
            getLogger().severe("Failed to unload DataManager and shut down Database.");
            logStackTrace(e);
        }

        getLogger().info("Unloading GraveManager...");
        try {
            if (graveManager != null) {
                graveManager.unload();
                getLogger().info("Unloaded GraveManager Successfully.");
            }
        } catch (Exception e) {
            getLogger().severe("Failed to unload GraveManager.");
            logStackTrace(e);
        }

        getLogger().info("Unloading IntegrationManager...");
        try {
            if (integrationManager != null) {
                integrationManager.unload();
                integrationManager.unloadNoReload();
                getLogger().info("Unloaded IntegrationManager Successfully.");
            }
        } catch (Exception e) {
            getLogger().severe("Failed to unload IntegrationManager.");
            logStackTrace(e);
        }

        if (recipeManager != null) {
            getLogger().info("Unloading RecipeManager...");
            try {
                recipeManager.unload();
                getLogger().info("Unloaded RecipeManager Successfully.");
            } catch (Exception e) {
                getLogger().severe("Failed to unload RecipeManager.");
                logStackTrace(e);
            }
        }

        if (debugManager != null) {
            getLogger().info("Unloading DebugManager...");
            try {
                debugManager.unload();
                getLogger().info("Unloaded DebugManager Successfully.");
            } catch (Exception e) {
                getLogger().severe("Failed to unload DebugManager.");
                logStackTrace(e);
            }
        }

        if (graveScheduler != null) {
            getLogger().info("Shutting down SchedulerManager...");
            try {
                graveScheduler.cancelAll(this);
                getLogger().info("Shutting down SchedulerManager Successfully.");
            } catch (Exception e) {
                getLogger().severe("Failed to shut down SchedulerManager.");
                logStackTrace(e);
            }
        }
        getLogger().info("Shutdown Completed :)");
    }

    private void loadLibraries() {
        getLogger().info("Loading Libraries for GravesX");

        LibraryLoaderUtil libraryLoaderUtil = new LibraryLoaderUtil(this);

        getLogger().warning(getServer().getName() + " v." + getServer().getVersion() + " detected. Using BukkitLibraryManager to download and load libraries.");

        libraryLoaderUtil.loadLibrary("org{}bstats", "bstats-base", "3.2.1", "org{}bstats", "com{}ranull{}graves{}libraries{}bstats", false);
        libraryLoaderUtil.loadLibrary("org{}bstats", "bstats-bukkit", "3.2.1", "org{}bstats", "com{}ranull{}graves{}libraries{}bstats", false);

        libraryLoaderUtil.loadLibrary("com{}zaxxer", "HikariCP", "7.1.0", "com{}zaxxer{}hikari", "com{}ranull{}graves{}libraries{}hikari", false);
        libraryLoaderUtil.loadLibrary("org{}xerial", "sqlite-jdbc", "3.51.2.0", false);

        try {
            Class.forName("org.json.JSONObject");
        } catch (ClassNotFoundException e) {
            libraryLoaderUtil.loadLibrary("org{}json", "json", "20260814");
        }

        try {
            Class.forName("com.google.gson.Gson");
        } catch (ClassNotFoundException e) {
            libraryLoaderUtil.loadLibrary("com{}google{}code{}gson", "gson", "2.14.0", false);
        }

        try {
            Class.forName("com.google.common.collect.ImmutableList");
        } catch (ClassNotFoundException e) {
            libraryLoaderUtil.loadLibrary("com{}google{}guava", "guava", "33.7.2-jre", false);
        }

        //libraryLoaderUtil.loadLibrary("com{}github{}oshi", "oshi-core", "6.8.2", false);

        String storageType = Objects.requireNonNull(getConfig().getString("settings.storage.type")).toUpperCase();

        libraryLoaderUtil.loadLibrary("com{}h2database", "h2", "2.4.240", "org{}h2", "com{}ranull{}graves{}libraries{}h2", false, "https://repo1.maven.org/maven2/");

        switch (storageType) {
            case "POSTGRESQL":
                libraryLoaderUtil.loadLibrary("org{}postgresql", "postgresql", "42.7.13", "org{}postgresql", "com{}ranull{}graves{}libraries{}postgresql", false);
                break;
            case "MARIADB":
                libraryLoaderUtil.loadLibrary("com{}mysql", "mysql-connector-j", "26.7.0", "com{}mysql", "com{}ranull{}graves{}libraries{}mysql", false);
                libraryLoaderUtil.loadLibrary("org{}mariadb{}jdbc", "mariadb-java-client", "3.4.4", "org{}mariadb", "com{}ranull{}graves{}libraries{}mariadb", false);
                break;
            case "MYSQL":
                libraryLoaderUtil.loadLibrary("com{}mysql", "mysql-connector-j", "26.7.0", "com{}mysql", "com{}ranull{}graves{}libraries{}mysql", false);
                break;
            case "MSSQL":
                libraryLoaderUtil.loadLibrary("com{}microsoft{}sqlserver", "mssql-jdbc", "13.5.1.jre11-preview", "com{}microsoft", "com{}ranull{}graves{}libraries{}microsoft", false);
                break;
        }
        libraryLoaderUtil.loadLibrary("com{}github{}puregero", "multilib", "1.2.4", "com{}github{}puregero{}multilib", "com{}ranull{}graves{}libraries{}multilib", false, "https://repo.clojars.org/");
        libraryLoaderUtil.loadLibrary("org{}apache{}commons", "commons-text", "1.15.0", "org{}apache{}commons{}text", "com{}ranull{}graves{}libraries{}commonstext", false);

        getLogger().info("Finished Loading Libraries for GravesX.");
    }

    @Override
    public void saveDefaultConfig() {
        getConfigManager().ensureDefaultsExist();
    }

    @Override
    public void reloadConfig() {
        getConfigManager().reload();
        if (languageManager == null) {
            getLanguageManager();
        } else {
            languageManager.reload();
        }
    }

    @Override
    @NotNull
    public FileConfiguration getConfig() {
        return getConfigManager().config();
    }

    /** Starts a reload. Completion is logged only after database loading finishes. */
    public void reload() {
        reloadAsync();
    }

    /**
     * Reloads managers and waits asynchronously for all database loading tasks.
     *
     * @return completion after database cache application, or exceptional completion on failure
     */
    public CompletionStage<Void> reloadAsync() {
        if (!reloading.compareAndSet(false, true)) {
            getLogger().warning("Reload already in progress.");
            return CompletableFuture.failedFuture(
                    new IllegalStateException("Reload already in progress."));
        }

        long started = System.currentTimeMillis();
        getLogger().info("==== Reloading " + getName() + " ====");

        CompletableFuture<Void> result = new CompletableFuture<>();

        try {
            unloadAllForReload();
            loadAllAfterReload();
            dataManager.getLoadingCompletion().whenComplete((unused, error) -> {
                try {
                    if (error == null) {
                        long took = System.currentTimeMillis() - started;
                        infoMessage(getName() + " reloaded. (" + took + "ms)");
                    } else {
                        getLogger().severe("Reload failed while loading the database.");
                        logStackTrace(error);
                    }
                } finally {
                    reloading.set(false);
                    if (error == null) result.complete(null);
                    else result.completeExceptionally(error);
                }
            });
        } catch (Throwable error) {
            getLogger().severe("Reload failed: " + error.getMessage());
            logStackTrace(error);
            CompletionStage<Void> loading = dataManager == null
                    ? CompletableFuture.completedFuture(null)
                    : dataManager.getLoadingCompletion();
            loading.whenComplete((unused, loadError) -> {
                reloading.set(false);
                result.completeExceptionally(error);
            });
        }
        return result.minimalCompletionStage();
    }

    private void unloadAllForReload() {
        try {
            if (cacheManager != null && dataManager != null) {
                getLogger().info("Saving Grave inventories before reload...");
                for (Grave grave : getCacheManager().gravesToFlush()) {
                    try {
                        getDataManager().updateGraveMainThread(
                                grave, "inventory", InventoryUtil.inventoryToString(grave.getInventory(), this)
                        );
                        debugMessage("Saved inventory for grave UUID " + grave.getUUID() + " successfully", 2);
                    } catch (Exception e) {
                        getLogger().severe("Failed to save grave " + grave.getUUID() + " during reload: " + e.getMessage());
                        logStackTrace(e);
                    }
                }
                getLogger().info("Grave inventories saved.");
            }
        } catch (Exception e) {
            getLogger().warning("Failed to flush inventories during reload: " + e.getMessage());
            logStackTrace(e);
        }

        try {
            getSchedulerManager().cancelAll(this);
        } catch (Throwable ignored) {
        }
        tryUnload(graveScheduler, "SchedulerManager", "cancelAll", "shutdown", "close", "unload");
        try {
            if (graveScheduler != null) graveScheduler.cancelAll(this);
        } catch (Exception ignored) {
        }

        if (moduleManager != null) {
            try {
                getLogger().info("[Modules] Disabling modules...");
                moduleManager.disableAll();
                getLogger().info("[Modules] Modules disabled.");
            } catch (Exception e) {
                getLogger().severe("[Modules] Failed disabling modules during reload: " + e.getMessage());
                logStackTrace(e);
            }
        }

        try {
            HandlerList.unregisterAll(this);
        } catch (Exception e) {
            getLogger().warning("Failed to unregister all listeners: " + e.getMessage());
            logStackTrace(e);
        }

        try {
            unregisterListeners();
        } catch (Exception ignored) {
        }

        tryUnload(graveManager, "GraveManager", "unload", "shutdown", "close");
        try {
            if (graveManager != null) graveManager.unload();
        } catch (Exception e) {
            getLogger().severe("Failed to unload GraveManager during reload.");
            logStackTrace(e);
        }

        tryUnload(integrationManager, "IntegrationManager", "unload", "shutdown", "close");
        try {
            if (integrationManager != null) {
                integrationManager.unload();
                try {
                    if (getIntegrationManager().hasSkript()) {
                        integrationManager.unloadNoReload();
                    }
                } catch (Exception ignored) {
                    // ignore
                }
            }
        } catch (Exception e) {
            getLogger().severe("Failed to unload IntegrationManager during reload.");
            logStackTrace(e);
        }

        tryUnload(recipeManager, "RecipeManager", "unload", "reload", "shutdown", "close");

        tryUnload(chunkManager, "ChunkManager", "unload", "shutdown", "close", "disable");
        tryUnload(permissionManager, "PermissionManager", "unload", "shutdown", "close", "disable");
        tryUnload(particleManager, "ParticleManager", "unload", "shutdown", "close", "disable");
        tryUnload(entityManager, "EntityManager", "unload", "shutdown", "close", "disable");
        tryUnload(guiManager, "GUIManager", "unload", "shutdown", "close", "disable");
        tryUnload(hologramManager, "HologramManager", "unload", "shutdown", "close", "disable");
        tryUnload(entityDataManager, "EntityDataManager", "unload", "shutdown", "close", "disable");
        tryUnload(itemStackManager, "ItemStackManager", "unload", "shutdown", "close", "disable");
        tryUnload(blockManager, "BlockManager", "unload", "shutdown", "close", "disable");
        tryUnload(importManager, "ImportManager", "unload", "shutdown", "close", "disable");
        tryUnload(safeLocationManager, "SafeLocationManager", "unload", "shutdown", "close", "disable");
        tryUnload(locationManager, "LocationManager", "unload", "shutdown", "close", "disable");
        tryUnload(cacheManager, "CacheManager", "unload", "clear", "shutdown", "close", "disable");

        tryUnload(textDisplayManager, "TextDisplayManager", "unload", "shutdown", "close", "disable");
        tryUnload(armorStandManager, "ArmorStandManager", "unload", "shutdown", "close", "disable");

        try {
            if (dataManager != null) {
                getLogger().info("Waiting for pending grave database writes to finish before reload...");
                boolean drained = dataManager.awaitPendingWrites(10_000L);
                if (!drained) {
                    getLogger().severe("Timed out waiting for " + dataManager.getPendingWriteCount() + " database write(s) to finish. Some grave data may not be saved. If this happens regularly, your database may be unreachable, experiencing high latency, or unable to sustain the required write speeds.");
                }

                getLogger().info("Closing DataManager (DB) for reload...");
                dataManager.closeConnection();
                getLogger().info("DataManager closed.");
            }
        } catch (Exception e) {
            getLogger().severe("Failed to close DataManager during reload.");
            logStackTrace(e);
        }

        recipeManager = null;
        graveManager = null;
        chunkManager = null;
        permissionManager = null;
        particleManager = null;
        entityManager = null;
        guiManager = null;
        hologramManager = null;
        entityDataManager = null;
        itemStackManager = null;
        blockManager = null;
        importManager = null;
        safeLocationManager = null;
        locationManager = null;
        cacheManager = null;
        dataManager = null;
        textDisplayManager = null;
        armorStandManager = null;
        graveScheduler = null;

        moduleManager = null;

        getLogger().info("All managers unloaded and cleared.");
    }

    private void loadAllAfterReload() {
        RegisterGraveProviders.clear();
        getConfigManager().ensureDefaultsExist();
        getConfigManager().updateIfNeeded(isPluginDevelopmentBuild());
        getConfigManager().reload();
        if (languageManager == null) {
            getLanguageManager();
        } else {
            languageManager.reload();
        }
        saveTextFiles();

        loadLibraries();

        graveScheduler = new SchedulerManager(this);

        versionManager = new VersionManager();

        integrationManager.load();
        try {
            if (getIntegrationManager().hasSkript()) {
                integrationManager.loadNoReload();
            }
        } catch (Exception ignored) {
            // ignore
        }

        dataManager = new DataManager(this);
        cacheManager = new CacheManager(this);
        importManager = new ImportManager(this);
        blockManager = new BlockManager(this);
        itemStackManager = new ItemStackManager(this);
        entityDataManager = new EntityDataManager(this);
        hologramManager = new HologramManager(this);
        guiManager = new GUIManager(this);
        entityManager = new EntityManager(this);
        locationManager = new LocationManager(this);
        safeLocationManager = new SafeLocationManager(this);
        graveManager = new GraveManager(this);
        particleManager = new ParticleManager(this);
        permissionManager = new PermissionManager(this);
        chunkManager = new ChunkManager(this);

        getLogger().info("[Modules] Loading GravesX Modules...");

        moduleManager = new ModuleManager(this);
        moduleManager.setLibraryImporter(new LibbyImporter(this));
        deferModuleLoad = moduleManager.shouldDeferLoadOnExternalPlugins();

        List<ModuleInfo> detected = moduleManager.detectModules();
        if (detected.isEmpty()) {
            getLogger().info("[Modules] Detected 0 module(s).");
        } else {
            getLogger().info("[Modules] Detected " + detected.size() + " module(s):");
            for (ModuleInfo mi : detected) {
                int libs = (mi.libraries() == null) ? 0 : mi.libraries().size();
                getLogger().info("[Modules] - " + mi.name()
                        + " v" + mi.version()
                        + " (load=" + mi.loadPhase()
                        + ", folia=" + mi.supportsFolia()
                        + ", libs=" + libs + ")");
            }
        }

        if (deferModuleLoad) {
            moduleManager.loadAll();
        }

        if (versionManager.isHasTextDisplays()) {
            textDisplayManager = new TextDisplayManager(this);
            armorStandManager = new ArmorStandManager(this);
        } else {
            armorStandManager = new ArmorStandManager(this);
            textDisplayManager = null;
        }

        moduleManager.enableAll(GravesXModuleController.LoadPhase.STARTUP);

        DependencyEnableListener depListener = new DependencyEnableListener(moduleManager);
        getServer().getPluginManager().registerEvents(depListener, this);
        getSchedulerManager().runTask(moduleManager::tryEnablePending);

        registerCommands();
        registerListeners();
        registerRecipes();
        loadProxyBridge();
        saveTextFiles();

        getSchedulerManager().runTaskLater(() -> {
            KeepInventoryDetector.install(this);
            KeepInventoryDetector.logWorldsWithGameruleKeepInventoryTrue(this);
        }, 1L);

        getServer().getPluginManager().registerEvents(new LateEnableHook(), this);

        moduleManager.enableAll(GravesXModuleController.LoadPhase.POSTWORLD);
        moduleManager.tryEnablePending();

        getSchedulerManager().runTask(() -> {
            compatibilityChecker();
            updateChecker();
            getConfigManager().updateIfNeeded(isPluginDevelopmentBuild());
            moduleManager.enableAll(GravesXModuleController.LoadPhase.COMPLETED);
            moduleManager.tryEnablePending();
            RegisterGraveProviders.bootstrapFromServices();
        });
        dataManager.startLoading();
    }

    private void tryUnload(Object target, String label, String... methodNames) {
        if (target == null) return;

        for (String name : methodNames) {
            try {
                Method m = target.getClass().getMethod(name);
                m.setAccessible(true);
                m.invoke(target);
                return;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable t) {
                getLogger().warning("Error unloading " + label + " via " + name + "(): " + t.getMessage());
                logStackTrace(t);
                return;
            }
        }
    }

    public void saveTextFiles() {
        ResourceUtil.copyResources("data/text/readme.txt", getDataFolder().getPath()
                + "/readme.txt", this);
        ResourceUtil.copyResources("data/text/placeholders.txt", getDataFolder().getPath()
                + "/placeholders.txt", this);

        if (integrationManager != null) {
            if (integrationManager.hasPlaceholderAPI()) {
                ResourceUtil.copyResources("data/text/placeholderapi.txt", getDataFolder().getPath()
                        + "/placeholderapi.txt", this);
            }

            if (integrationManager.hasFurnitureLib()) {
                ResourceUtil.copyResources("data/text/furniturelib.txt", getDataFolder().getPath()
                        + "/furniturelib.txt", this);
            }

            if (integrationManager.hasSkript()) {
                ResourceUtil.copyResources("data/text/skript.txt", getDataFolder().getPath()
                        + "/skript.txt", this);
            }
        }
    }

    public void registerListeners() {
        getServer().getPluginManager().registerEvents(new PlayerInteractListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerInteractEntityListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerMoveListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerBucketListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerJoinListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerQuitListener(this), this);
        if (getVersionManager().isFolia()) {
            getServer().getPluginManager().registerEvents(new PlayerAfterRespawnListener(this), this);
        } else {
            getServer().getPluginManager().registerEvents(new PlayerRespawnListener(this), this);
        }
        getServer().getPluginManager().registerEvents(new PlayerTeleportListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerDropItemListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerDeathListener(this), this);
        getServer().getPluginManager().registerEvents(new EntityDeathListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockEntityExplodeListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockBurnAndIgniteListener(this), this);
        getServer().getPluginManager().registerEvents(new EntityDamageByEntityListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockPlaceListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockBreakListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockFromToListener(this), this);
        getServer().getPluginManager().registerEvents(new BlockPistonExtendListener(this), this);
        getServer().getPluginManager().registerEvents(new HangingBreakListener(this), this);
        getServer().getPluginManager().registerEvents(new InventoryClickListener(this), this);
        getServer().getPluginManager().registerEvents(new InventoryDragListener(this), this);
        getServer().getPluginManager().registerEvents(new InventoryCloseListener(this), this);
        getServer().getPluginManager().registerEvents(new InventoryOpenListener(this), this);
        getServer().getPluginManager().registerEvents(new CreatureSpawnListener(this), this);
        getServer().getPluginManager().registerEvents(new ExplosionPrimeListener(this), this);
        getServer().getPluginManager().registerEvents(new ProjectileHitListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerLocaleChangeListener(this), this);

        boolean entitiesLoadEvent;
        try {
            Class.forName("org.bukkit.event.world.EntitiesLoadEvent");
            entitiesLoadEvent = true;
        } catch (ClassNotFoundException exception) {
            entitiesLoadEvent = false;
        }

        if (entitiesLoadEvent) {
            getServer().getPluginManager().registerEvents(new dev.cwhead.GravesX.listener.HologramEntitiesLoadListener(this), this);
        } else {
            getServer().getPluginManager().registerEvents(new dev.cwhead.GravesX.listener.HologramChunkLoadListener(this), this);
        }

        // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
        if (!versionManager.is_v1_7()) {
            getServer().getPluginManager().registerEvents(new PlayerInteractAtEntityListener(this), this);
        }

        //getServer().getPluginManager().registerEvents(new GraveTestListener(this), this); // Test Listener
    }

    public void unregisterListeners() {
        HandlerList.unregisterAll(this);
    }

    private void registerRecipes() {
        if (versionManager.hasPersistentData() && !versionManager.isMohist()) {
            recipeManager = new RecipeManager(this);
        }
    }

    private void registerCommands() {
        PluginCommand gravesPluginCommand = getCommand("graves");

        if (gravesPluginCommand != null) {
            GravesCommand gravesCommand = new GravesCommand(this);

            gravesPluginCommand.setExecutor(gravesCommand);
            gravesPluginCommand.setTabCompleter(new GravesTabCompleter(this));
        }

        PluginCommand cmd = getCommand("gravesmodule");
        if (cmd != null) {
            GxModulesCommand handler = new GxModulesCommand(moduleManager, this);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }
    }

    /**
     * Sends a debug message using {@link DebugManager}.
     *
     * @param string the message
     * @param level  0=Nothing, 1=info, 2=warnings
     */
    public void debugMessage(String string, int level) {
        getDebugManager().debug(string, level);
    }

    /**
     * Sends a database debug message, controlled by {@code settings.debug.database-level}.
     *
     * @param string the message
     * @param level  0=Nothing, 1=Information, 2=Failures
     */
    public void databaseDebug(String string, int level) {
        getDebugManager().database("[Database] " + string, level);
    }

    /**
     * Logs a warning message to the console with a "Warning" prefix.
     *
     * @param string the message to log
     */
    public void warningMessage(String string) {
        getLogger().warning("Warning: " + string);
    }

    /**
     * Logs a compatibility-related warning message to the console.
     *
     * @param string the message to log
     */
    public void compatibilityMessage(String string) {
        getLogger().warning("Compatibility: " + string + " This is not a bug.");
    }

    /**
     * Logs an informational message to the console.
     *
     * @param string the message to log
     */
    public void infoMessage(String string) {
        getLogger().info("Information: " + string);
    }

    /**
     * Logs a test message to the console. Used for internal/debug purposes.
     *
     * @param string the message to log
     */
    public void testMessage(String string) {
        getLogger().info("Test: " + string);
    }

    /**
     * Logs an update message to the console.
     *
     * @param string the message to log
     */
    public void updateMessage(String string) {
        getLogger().info("Update: " + string);
    }

    /**
     * Logs an integration message to the console as an info message by default.
     *
     * @param string the message to log
     */
    public void integrationMessage(String string) {
        integrationMessage(string, "info");
    }

    /**
     * Logs an integration message to the console with the specified message level.
     *
     * @param string      the message to log
     * @param messageType the type of message: "info", "warn", or "severe"
     */
    public void integrationMessage(String string, String messageType) {
        switch (messageType) {
            case "warning", "warn" -> getLogger().warning("Integration: " + string);
            case "severe", "error" -> getLogger().severe("Integration: " + string);
            case "info", "debug" -> getLogger().info("Integration: " + string);
            default -> getLogger().info("Integration: " + string);
        }
    }

    /**
     * Asynchronously checks for plugin updates based on the configured update check setting.
     * Logs messages indicating whether the plugin is outdated, up to date, or a development build.
     * Also handles malformed version formats gracefully.
     */
    private void updateChecker() {
        String installedVersion = getDescription().getVersion();
        boolean isDevelopmentBuild = installedVersion.matches("(?i)^\\d+(?:\\.\\d+)+(?:-self|-build\\d+)$");

        if (isDevelopmentBuild) {
            setPluginDevelopmentBuild(true);
        }

        if (getConfig().getBoolean("settings.update.check")) {
            getSchedulerManager().runTaskAsynchronously(() -> {
                String latestVersion = getLatestVersion();

                if (latestVersion != null && !installedVersion.equalsIgnoreCase(latestVersion)) {
                    try {
                        String comparableInstalledVersion = installedVersion.replaceFirst("(?i)(-self|-build\\d+)$", "");
                        String comparableLatestVersion = latestVersion.replaceFirst("(?i)(-self|-build\\d+)$", "");

                        int comparisonResult = compareVersions(comparableInstalledVersion, comparableLatestVersion);

                        if (comparisonResult < 0) {
                            setPluginOutdatedBuild(true);
                            getLogger().warning("You are using an outdated version of " + getDescription().getName() + ".");
                            getLogger().warning("Installed Version: " + installedVersion);
                            getLogger().warning("Latest Version:  " + latestVersion);
                            getLogger().warning("Grab the latest release from https://www.spigotmc.org/resources/" + getSpigotID() + "/");
                        } else if (comparisonResult > 0 || isDevelopmentBuild) {
                            setPluginDevelopmentBuild(true);
                            getLogger().severe("You are running " + getDescription().getName() + " version " + installedVersion + ", which is a development build and is not production safe.");
                            getLogger().severe("THERE WILL NOT BE SUPPORT IF YOU LOSE GRAVE DATA FROM DEVELOPMENT OR COMPILED BUILDS. THIS BUILD IS FOR TESTING PURPOSES ONLY");
                            getLogger().severe("Keep note that you are using a development version when you report bugs.");
                            getLogger().severe("If the same issue occurs in "  + latestVersion + ", then let us know in https://discord.ranull.com/.");
                        } else {
                            getLogger().info("You are running the latest version of " + getDescription().getName() + ".");
                        }
                    } catch (NumberFormatException exception) {
                        setPluginUnknownBuild(true);
                        getLogger().severe("NumberFormatException: " + exception.getMessage());
                        if (!installedVersion.equalsIgnoreCase(latestVersion)) {
                            getLogger().severe("You are either running an outdated version of " + getDescription().getName() + " or a development version.");
                            getLogger().severe("Installed Version: " + installedVersion);
                            getLogger().severe("Latest Version:  " + latestVersion);
                        }
                    }
                } else if (isDevelopmentBuild) {
                    setPluginDevelopmentBuild(true);
                    getLogger().severe("You are running " + getDescription().getName() + " version " + installedVersion + ", which is a development build and is not production safe.");
                    getLogger().severe("THERE WILL NOT BE SUPPORT IF YOU LOSE GRAVE DATA FROM DEVELOPMENT OR COMPILED BUILDS. THIS BUILD IS FOR TESTING PURPOSES ONLY");
                    getLogger().severe("Keep note that you are using a development version when you report bugs.");
                    if (latestVersion != null) {
                        getLogger().severe("If the same issue occurs in "  + latestVersion + ", then let us know in https://discord.ranull.com/.");
                    }
                }
            });
        }
    }

    /**
     * Compares two semantic version strings (e.g., "1.16.5" vs. "1.18").
     * <p>
     * Each version string is split by the period (.) character, and each corresponding
     * segment is compared numerically. If one version has more segments than the other,
     * missing or non-numeric segments are treated as 0.
     * </p>
     *
     * @param version1 the first version string to compare
     * @param version2 the second version string to compare
     * @return -1 if {@code version1} is lower than {@code version2},
     *          1 if {@code version1} is higher than {@code version2},
     *          0 if both versions are equal
     */
    private int compareVersions(String version1, String version2) {
        String[] levels1 = version1.split("\\.");
        String[] levels2 = version2.split("\\.");

        int length = Math.max(levels1.length, levels2.length);
        for (int i = 0; i < length; i++) {
            int v1 = i < levels1.length ? parseVersionPart(levels1[i]) : 0;
            int v2 = i < levels2.length ? parseVersionPart(levels2[i]) : 0;

            if (v1 < v2) {
                return -1;
            }
            if (v1 > v2) {
                return 1;
            }
        }
        return 0;
    }

    /**
     * Attempts to parse a version segment to an integer.
     * Returns 0 if parsing fails.
     *
     * @param part the version segment as a string
     * @return the parsed integer or 0 if invalid
     */
    private int parseVersionPart(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Checks for server and version compatibility, and sets the appropriate
     * compatibility handler depending on whether the server supports {@code BlockData}.
     * <p>
     * Outputs informational messages about potential issues when running on legacy versions,
     * Bukkit, or Mohist servers.
     * </p>
     */
    private void compatibilityChecker() {
        compatibility = versionManager.hasBlockData() ? new CompatibilityBlockData() : new CompatibilityMaterialData();

        if (!versionManager.hasBlockData()) {
            infoMessage("Legacy version detected, Graves will run but may have problems with material names, " +
                    "the default config is setup for the latest version of the game, you can alter the config manually to fix " +
                    "any issues you encounter, you will need to find the names of materials and sounds for your version.");
        }

        if (versionManager.isBukkit()) {
            infoMessage("Bukkit detected, some functions won't work on Bukkit, like hex codes.");
        }

        if (versionManager.isMohist()) {
            infoMessage("Mohist detected, not injecting custom recipes. We also do not recommend Mohist nor will provide support if something goes wrong. Read here why: https://essentialsx.net/do-not-use-mohist.html");
        }
    }

    public void dumpServerInfo(CommandSender commandSender) {
        if (!isEnabled()) return;

        getSchedulerManager().runTaskAsynchronously(() -> {
            final String serverDumpInfo = ServerUtil.getServerDumpInfo(this);
            String message = serverDumpInfo;

            final String method = getConfig().getString("settings.dump.method", "MCLOGS").trim().toUpperCase();

            String response = null;
            try {
                switch (method) {
                    case "HASTEBIN":
                    case "TOPTAL": {
                        org.bukkit.configuration.ConfigurationSection tp =
                                getConfig().getConfigurationSection("settings.dump.toptal");
                        String token = tp != null ? tp.getString("token", "") : "";
                        response = ToptalUtil.post(serverDumpInfo, token);
                        break;
                    }
                    case "MCLOGS":
                        response = MclogsUtil.postLogToMclogs(serverDumpInfo);
                        break;
                    case "PASTEBIN": {
                        org.bukkit.configuration.ConfigurationSection pb =
                                getConfig().getConfigurationSection("settings.dump.pastebin");
                        String devKey  = pb != null ? pb.getString("dev-key", "") : "";
                        String userKey = pb != null ? pb.getString("user-key", "") : "";
                        String privacy = pb != null ? pb.getString("privacy", "UNLISTED") : "UNLISTED";
                        String expire  = pb != null ? pb.getString("expire", "1W") : "1W";
                        String title   = "GravesX Dump " + System.currentTimeMillis();

                        response = PastebinUtil.post(
                                devKey, userKey, title, serverDumpInfo, privacy, expire
                        );
                        break;
                    }
                    default:
                        getLogger().warning("Unknown dump method '" + method + "', falling back to local file.");
                }
            } catch (Exception ex) {
                getLogger().severe("Failed to dump info. You will need to either switch provider or provide the plugin version when reporting dump info.");
                logStackTrace(ex);
            }

            if (response != null && !response.isBlank()) {
                message = response;
                getLogger().info("Log uploaded successfully. URL: " + response);
            } else {
                try {
                    File dumpDir = new File(getDataFolder(), "dump");
                    if (!dumpDir.exists() && !dumpDir.mkdirs()) {
                        throw new IOException("Could not create dump directory: " + dumpDir.getAbsolutePath());
                    }
                    String name = "gravesx-dump-" + System.currentTimeMillis() + ".txt";
                    File dumpFile = new File(dumpDir, name);
                    try (OutputStream os = new FileOutputStream(dumpFile);
                         Writer w = new OutputStreamWriter(os, StandardCharsets.UTF_8)) {
                        w.write(serverDumpInfo);
                    }
                    message = dumpFile.getAbsolutePath();
                } catch (IOException ioe) {
                    logStackTrace(ioe);
                }
            }

            commandSender.sendMessage(
                    ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "Dumped: " + message
            );
        });
    }

    /**
     * @return the {@link VersionManager} responsible for handling Minecraft version compatibility.
     */
    public VersionManager getVersionManager() {
        return versionManager;
    }

    /**
     * @return the {@link IntegrationManager} that manages third-party plugin integrations.
     */
    public IntegrationManager getIntegrationManager() {
        return integrationManager;
    }

    /**
     * @return the {@link GraveManager} that handles the creation and management of graves.
     */
    public GraveManager getGraveManager() {
        return graveManager;
    }

    /**
     * @deprecated Use {@link TextDisplayManager} or {@link ArmorStandManager} directly for proper hologram functionality. Retained for backwards compatibility.
     *
     * @return the {@link HologramManager} for displaying holographic text or elements above graves.
     */
    @Deprecated (since = "2026.4.9.1")
    public HologramManager getHologramManager() {
        return hologramManager;
    }

    /**
     * @return the {@link BlockManager} that manages custom block-related functionality.
     */
    public BlockManager getBlockManager() {
        return blockManager;
    }

    /**
     * @return the {@link ItemStackManager} that handles item serialization and manipulation.
     */
    public ItemStackManager getItemStackManager() {
        return itemStackManager;
    }

    /**
     * @return the {@link EntityDataManager} used for storing and retrieving entity-specific data.
     */
    public EntityDataManager getEntityDataManager() {
        return entityDataManager;
    }

    /**
     * @return the {@link CacheManager} responsible for caching frequently accessed data.
     */
    public CacheManager getCacheManager() {
        return cacheManager;
    }

    /**
     * @return the {@link DataManager} that manages persistent plugin data and file I/O.
     */
    public DataManager getDataManager() {
        return dataManager;
    }

    /**
     * @return the {@link ImportManager} used for importing data from other plugins or older formats.
     */
    public ImportManager getImportManager() {
        return importManager;
    }

    /**
     * @return the {@link GUIManager} that handles graphical user interfaces shown to players.
     */
    public GUIManager getGUIManager() {
        return guiManager;
    }

    /**
     * @return the {@link RecipeManager} responsible for managing custom recipes.
     */
    @Deprecated (forRemoval = true, since = "4.9.10.10")
    public RecipeManager getRecipeManager() {
        return recipeManager;
    }

    /**
     * @return the {@link LocationManager} that handles location serialization and retrieval.
     */
    public LocationManager getLocationManager() {
        return locationManager;
    }

    /**
     * @return the {@link SafeLocationManager} that handles efficient safe location serialization and retrieval.
     */
    public SafeLocationManager getSafeLocationManager() {
        return safeLocationManager;
    }

    /**
     * @return the {@link EntityManager} for managing in-game entities related to graves.
     */
    public EntityManager getEntityManager() {
        return entityManager;
    }

    /**
     * @return the {@link ParticleManager} that manages particle effects used by the plugin.
     */
    public ParticleManager getParticleManager() {
        return particleManager;
    }

    /**
     * @return the {@link DebugManager} that manages debugging used by the plugin.
     */
    public DebugManager getDebugManager() {
        return debugManager;
    }

    /**
     * @return the {@link PermissionManager} that manages permission handling used by this plugin.
     */
    public PermissionManager getPermissionManager() {
        return permissionManager;
    }

    /**
     * @return the {@link LanguageManager} that manages Languages used by this plugin.
     */
    public LanguageManager getLanguageManager() {
        if (languageManager == null) languageManager = new LanguageManager(this);
        return languageManager;
    }

    /**
     * @return the {@link ConfigManager} that manages Configuration used by this plugin.
     */
    public ConfigManager getConfigManager() {
        return configManager;
    }

    /**
     * @return the {@link ChunkManager} that manages Chunks used by this plugin.
     */
    public ChunkManager getChunkManager() {
        return chunkManager;
    }

    /**
     * @return the {@link SchedulerManager} that manages Scheduling used by this plugin.
     */
    public SchedulerManager getSchedulerManager() {
        return graveScheduler;
    }

    /**
     * @return the {@link TextDisplayManager} that manages Text Displays used by this plugin.
     */
    public TextDisplayManager getTextDisplayManager() {
        if (textDisplayManager != null) {
            return textDisplayManager;
        } else {
            throw new GravesXMethodNotSupportedException("TextDisplay is not supported on " + getVersionManager().getVersion() + ".");
        }
    }

    /**
     * @return the {@link ArmorStandManager} that manages ArmorStands used by this plugin.
     */
    public ArmorStandManager getArmorStandManager() {
        return armorStandManager;
    }

    /**
     * @return the {@link Compatibility} handler that ensures functionality across Minecraft versions and server platforms.
     */
    public Compatibility getCompatibility() {
        return compatibility;
    }

    /**
     * @return the {@link GlobalScheduler} used for running asynchronous or scheduled plugin tasks.
     * @deprecated Will be removed in {@code 2027.4.9.1}. Use
     * {@link #getSchedulerManager()} ()}{@link dev.cwhead.GravesX.manager.SchedulerManager} instead
     */
    @Deprecated (forRemoval = true)
    @ApiStatus.ScheduledForRemoval(inVersion = "2027.4.9.1")
    public GlobalScheduler getGravesXScheduler() {
        debugMessage("Method plugin.getGravesXScheduler() is deprecated and set for removal in 2027.4.9.1. We recommend using plugin.getSchedulerManager()", 2);
        return getSchedulerManager().getScheduler();
    }

    /**
     * Returns the plugin's current release type.
     *
     * @return a string indicating whether the build is Development, Outdated, Unknown, or Production.
     */
    public String getPluginReleaseType() {
        if (isPluginDevelopmentBuild()) {
            return "Development Build";
        } else if (isPluginOutdatedBuild()) {
            return "Outdated Build";
        } else if (isPluginUnknownBuild()) {
            return "Unknown Build";
        } else {
            return "Production Build";
        }
    }

    /**
     * Gets a configuration section based on a specific grave.
     *
     * @param config the config key.
     * @param grave the grave instance.
     * @return the matching configuration section, or default if none match.
     * @deprecated Will be removed in {@code 2027.4.9.1}. Use
     * {@link #getConfigManager()}{@link dev.cwhead.GravesX.manager.ConfigManager#getConfigSection(String, Grave)}
     * instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "2027.4.9.1")
    public ConfigurationSection getConfig(String config, Grave grave) {
        debugMessage("Graves#getConfig(String, Grave) is deprecated and will be removed in 2027.4.9.1. Use Graves#getConfigManager().getConfigSection(String, Grave) instead", 2);
        return getConfigManager().getConfigSection(config, grave);
    }

    /**
     * Gets a configuration section for a list of graves.
     * Returns the first matching config found, or the default if none match.
     *
     * @param config the config key.
     * @param graveList the list of graves.
     * @return the matching configuration section, or default if none match.
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getConfigManager()}{@link ConfigManager#getConfigSection(String, List)}
     * instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public ConfigurationSection getConfig(String config, List<Grave> graveList) {
        debugMessage("Graves#getConfig(String, List<Grave>) is deprecated and will be removed in 4.9.12.1. Use Graves#getConfigManager().getConfigSection(String, List<Grave>) instead", 2);
        return getConfigManager().getConfigSection(config, graveList);
    }

    /**
     * Gets a configuration section based on a specific entity.
     *
     * @param config the config key.
     * @param entity the entity.
     * @return the matching configuration section, or default if none match.
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getConfigManager()}{@link ConfigManager#getConfigSection(String, Entity)}
     * instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public ConfigurationSection getConfig(String config, Entity entity) {
        debugMessage("Graves#getConfig(String, Entity) is deprecated and will be removed in 4.9.12.1. Use Graves#getConfigManager().getConfigSection(String, Entity) instead", 2);
        return getConfigManager().getConfigSection(config, entity);
    }

    /**
     * Gets a configuration section based on a specific entity and its permission list.
     *
     * @param config the config key.
     * @param entity the entity.
     * @param permissionList the permissions associated with the entity.
     * @return the matching configuration section, or default if none match.
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getConfigManager()}{@link ConfigManager#getConfigSection(String, Entity, List)}
     * instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public ConfigurationSection getConfig(String config, Entity entity, List<String> permissionList) {
        debugMessage("Graves#getConfig(String, Entity, List<String>) is deprecated and will be removed in 4.9.12.1. Use Graves#getConfigManager().getConfigSection(String, Entity, List<String>) instead", 2);
        return getConfigManager().getConfigSection(config, entity, permissionList);
    }

    /**
     * Resolves the most appropriate configuration section based on entity type and permissions.
     *
     * @param config the config key.
     * @param entityType the type of entity.
     * @param permissionList a list of permissions to prioritize.
     * @return the best matching configuration section.
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getConfigManager()}{@link ConfigManager#getConfigSection(String, EntityType, java.util.List)}
     * instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public ConfigurationSection getConfig(String config, EntityType entityType, List<String> permissionList) {
        debugMessage("Graves#getConfig(String, EntityType, List<String>) is deprecated and will be removed in 4.9.12.1. Use Graves#getConfigManager().getConfigSection(String, EntityType, List<String>) instead", 2);
        return getConfigManager().getConfigSection(config, entityType, permissionList);
    }

    /**
     * Builds a sorted list of permission keys for a given entity (player).
     *
     * @param entity the entity (usually a Player).
     * @return a sorted list of permission keys that match configuration sections.
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getConfigManager()}{@link ConfigManager#getPermissionList(Entity)}
     * instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public List<String> getPermissionList(Entity entity) {
        debugMessage("Graves#getPermissionList(Entity) is deprecated and will be removed in 4.9.12.1. Use Graves#getConfigManager().getPermissionList(Entity) instead", 2);
        return getConfigManager().getPermissionList(entity);
    }

    /**
     * @return the parent folder where all plugins are stored.
     */
    public final File getPluginsFolder() {
        return getConfigManager().getPluginsFolder();
    }

    /**
     * @return the current version of the Graves plugin from plugin.yml.
     */
    public String getVersion() {
        return getDescription().getVersion();
    }

    /**
     * @return the latest available version from Spigot update checking.
     */
    public String getLatestVersion() {
        return UpdateUtil.getLatestVersion(getSpigotID());
    }

    /**
     * @return the Spigot plugin resource ID used for update checking.
     */
    public final int getSpigotID() {
        return 118271;
    }

    /**
     * Logs the full stack trace of an exception to the plugin logger.
     *
     * @param e the exception to log.
     */
    public void logStackTrace(Exception e) {
        logStackTrace((Throwable) e);
    }

    /**
     * Logs the full stack trace of a throwable to the plugin logger.
     *
     * @param t the throwable to log.
     */
    public void logStackTrace(Throwable t) {
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        printThrowable(t, "", seen);
    }

    private void printThrowable(Throwable t, String prefix, java.util.Set<Throwable> seen) {
        if (t == null || seen.contains(t)) return;
        seen.add(t);
        getLogger().severe(prefix + t);
        for (StackTraceElement e : t.getStackTrace()) {
            getLogger().severe("  at " + e);
        }
        Throwable[] suppressed = t.getSuppressed();
        if (suppressed != null) {
            for (Throwable s : suppressed) {
                printThrowable(s, "Suppressed: ", seen);
            }
        }
        Throwable cause = t.getCause();
        if (cause != null) {
            printThrowable(cause, "Caused by: ", seen);
        }
    }

    public ModuleManager getModuleManager() {
        return moduleManager;
    }

    /**
     * Logs information about a grave that has invalid or incomplete data.
     *
     * @param grave_uuid the UUID of the affected grave.
     * @param affectedGraveLocation the location of the grave.
     * @param invalidationReason reasons the grave is considered invalid.
     */
    public void logInvalidGraveSite(String grave_uuid, Location affectedGraveLocation, List<String> invalidationReason) {
        String graveWorld;
        try {
            graveWorld = Objects.requireNonNull(affectedGraveLocation.getWorld()).getName();
        } catch (Exception e) {
            graveWorld = "Unknown";
        }
        String graveX = String.valueOf(affectedGraveLocation.getBlockX());
        String graveY = String.valueOf(affectedGraveLocation.getBlockY());
        String graveZ = String.valueOf(affectedGraveLocation.getBlockZ());
        debugMessage("Grave "
                + grave_uuid
                + " at location World: "
                + graveWorld
                + ", x: "
                + graveX
                + ", y: "
                + graveY
                + ", z: "
                + graveZ
                + " has the following missing from grave data: "
                + String.join(", ", invalidationReason)
                + ". This shouldn't affect grave behavior. Do not report this as a bug.", 2);
    }

    /**
     * Checks whether the given player has been granted the specified permission.
     *
     * @param permission the permission to check
     * @param player the player whose permissions are being checked
     * @return {@code true} if the player has the permission, otherwise {@code false}
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getPermissionManager()}{@link PermissionManager#hasGrantedPermission(String, Player)} instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public boolean hasGrantedPermission(String permission, Player player) {
        debugMessage("Graves#hasGrantedPermission(String, Player) is deprecated and will be removed in 4.9.12.1. Use Graves#getPermissionManager().hasGrantedPermission(String, Player) instead", 2);
        return getPermissionManager().hasGrantedPermission(permission, player);
    }

    /**
     * Checks whether the given offline player has been granted the specified permission.
     *
     * @param permission the permission to check
     * @param offlinePlayer the offline player whose permissions are being checked
     * @return {@code true} if the offline player has the permission, otherwise {@code false}
     * @deprecated Will be removed in {@code 4.9.12.1}. Use
     * {@link #getPermissionManager()}{@link PermissionManager#hasGrantedPermission(String, OfflinePlayer)} instead.
     */
    @Deprecated(since = "4.9.10.1")
    @ApiStatus.ScheduledForRemoval(inVersion = "4.9.12.1")
    public boolean hasGrantedPermission(String permission, OfflinePlayer offlinePlayer) {
        debugMessage("Graves#hasGrantedPermission(String, OfflinePlayer) is deprecated and will be removed in 4.9.12.1. Use Graves#getPermissionManager().hasGrantedPermission(String, OfflinePlayer) instead", 2);
        return getPermissionManager().hasGrantedPermission(permission, offlinePlayer);
    }

    /**
     * @return true if this is a development build.
     */
    public boolean isPluginDevelopmentBuild() {
        return isDevelopmentBuild;
    }

    /**
     * @return true if this build is marked as outdated.
     */
    public boolean isPluginOutdatedBuild() {
        return isOutdatedBuild;
    }

    /**
     * @return true if this build's status is unknown.
     */
    public boolean isPluginUnknownBuild() {
        return isUnknownBuild;
    }

    /**
     * Sets whether this is a development build.
     *
     * @param value true for development build
     */
    public void setPluginDevelopmentBuild(boolean value) {
        isDevelopmentBuild = value;
    }

    /**
     * Sets whether this build is marked as outdated.
     *
     * @param value true for outdated build
     */
    public void setPluginOutdatedBuild(boolean value) {
        isOutdatedBuild = value;
    }

    /**
     * Sets whether this build's status is unknown.
     *
     * @param value true for unknown build
     */
    public void setPluginUnknownBuild(boolean value) {
        isUnknownBuild = value;
    }
}
