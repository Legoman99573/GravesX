package com.ranull.graves.manager;

import dev.cwhead.GravesX.compatibility.CompatibilityTeleport;
import com.ranull.graves.Graves;
import com.ranull.graves.compatibility.CompatibilityInventoryView;
import com.ranull.graves.data.BlockData;
import com.ranull.graves.data.ChunkData;
import com.ranull.graves.data.EntityData;
import com.ranull.graves.data.HologramData;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.inventory.GraveList;
import com.ranull.graves.inventory.GraveMenu;
import com.ranull.graves.type.Grave;
import com.ranull.graves.util.InventoryUtil;
import com.ranull.graves.util.LocationUtil;
import com.ranull.graves.util.MaterialUtil;
import dev.cwhead.GravesX.api.provider.GraveProvider;
import dev.cwhead.GravesX.api.provider.RegisterGraveProviders;
import dev.cwhead.GravesX.event.*;
import dev.cwhead.GravesX.exception.GravesXGraveProviderException;
import dev.cwhead.GravesX.exception.GravesXNullPointerException;
import me.jay.GravesX.util.pluginsWithoutMavenReposOrUsefulApiDocsThatCauseBugs.ReflectSupportAE;
import com.ranull.graves.util.StringUtil;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Skull;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.lang.reflect.Method;

/**
 * Manages the operations and lifecycle of graves within the Graves plugin.
 */
public class GraveManager {

    /**
     * The main plugin instance associated with Graves.
     * <p>
     * This {@link Graves} instance represents the core plugin that this Graves is part of. It provides access
     * to the plugin's functionality, configuration, and other services.
     * </p>
     */
    private final Graves plugin;

    /**
     * Determine all graves that have a grave present. Ignore further if the grave exists. This helps with massive graves.
     */
    private final Set<UUID> knownGraves = Collections.newSetFromMap(new ConcurrentHashMap<>());

    /**
     * Graves whose loot completion (loot commands, message, zombie, experience, removal) has been
     * claimed. Shared by every loot path so that viewers closed by {@link #removeGrave(Grave)}
     * do not loot the same grave again. Weak keys avoid retaining graves once they are gone.
     */
    private final Set<Grave> lootedGraves = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<Grave, Boolean>()));

    /**
     * The player who most recently took an item out of each grave's inventory. Used to tie the
     * looted zombie to the player who actually looted the grave rather than whichever viewer
     * closed it first. Weak keys avoid retaining graves once they are gone.
     */
    private final Map<Grave, UUID> graveLooters = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Initializes the GraveManager with the specified plugin instance.
     *
     * @param plugin the Graves plugin instance.
     */
    public GraveManager(@NotNull Graves plugin) {
        this.plugin = plugin;
        plugin.getSchedulerManager().runTask(this::startGraveTimer);
    }

    /**
     * Starts the grave timer task that periodically checks and updates graves.
     */
    private void startGraveTimer() {
        plugin.getSchedulerManager().runTaskTimer(() -> {
            try {
                checkAndUpdateGraves();
            } catch (Throwable t) {
                plugin.debugMessage("Failed to tick grave task. Graves may not update this tick. (This is normal for servers that are having TPS loss.)" ,2);
            }
        }, 20L, 20L);
    }

    /**
     * Checks and updates graves, entities, and blocks, removing expired elements and triggering necessary events.
     */
    private void checkAndUpdateGraves() {
        List<Grave> graveRemoveList = new ArrayList<>();
        List<EntityData> entityDataRemoveList = new ArrayList<>();
        List<BlockData> blockDataRemoveList = new ArrayList<>();

        processGraves(graveRemoveList);

        processChunks(entityDataRemoveList, blockDataRemoveList);

        processHologramDataTick(entityDataRemoveList);

        removeExpiredElements(graveRemoveList, entityDataRemoveList, blockDataRemoveList);

        if (!graveRemoveList.isEmpty() && plugin.getConfigManager().getConfigSection("grave.check-missing-graves", graveRemoveList.getFirst()).getBoolean("grave.check-missing-graves", false)) {
            restoreMissingGraves();
            plugin.getHologramManager().purgeLingeringHolograms();
        }
    }

    /**
     * Processes all graves to check their remaining time and protection status.
     *
     * @param graveRemoveList the list to which graves to be removed will be added.
     */
    private void processGraves(List<Grave> graveRemoveList) {
        Iterable<Grave> graves = plugin.getCacheManager().graves();

        for (Grave grave : graves) {
            long remainingTime = grave.getTimeAliveRemaining();


            // -1 = unlimited / disabled timer
            if (remainingTime == -1 || grave.isAbandoned()) {
                if (grave.getTimeAlive() != -1) {
                    grave.setTimeAliveRemaining(-1);
                    plugin.getCacheManager().saveGrave(grave);
                }
                continue;
            }

            plugin.debugMessage(
                    "Checking grave: " + grave.getUUID() + " with remaining time: " + formatMillis(remainingTime),
                    1
            );

            if (remainingTime <= 0L) {
                handleGraveTimeout(grave, graveRemoveList);
                continue;
            }

            if (grave.getProtection()) {
                long protectionRemaining = grave.getTimeProtectionRemaining();
                if (protectionRemaining != -1L && protectionRemaining <= 0L) {
                    toggleGraveProtection(grave);
                }
            }
        }
    }

    /**
     * Converts Grave time from milliseconds to human-readable time
     * @param millis the amount of milliseconds raw
     *
     * @return the remaining time for a grave in human-readable format.
     */
    public static String formatMillis(long millis) {
        long totalSeconds = millis / 1000;

        if (totalSeconds < 0) {
            return "Unlimited";
        }

        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;

        StringBuilder sb = new StringBuilder();

        if (hours > 0) {
            sb.append(hours).append("h ");
        }
        if (minutes > 0) {
            sb.append(minutes).append("m ");
        }

        sb.append(seconds).append("s");

        return sb.toString().trim();
    }


    /**
     * Handles the timeout or abandonment of a grave by firing the
     * GraveTimeoutEvent and then either dropping its contents (timeout)
     * or moving it into abandoned logic.
     *
     * @param grave           the grave to check.
     * @param graveRemoveList graves to remove get added here.
     */
    private void handleGraveTimeout(Grave grave, List<Grave> graveRemoveList) {
        long remaining = grave.getTimeAliveRemaining();

        if (remaining != -1L) {
            plugin.debugMessage("GraveTimeout check for " + grave.getUUID(), 1);

            if (remaining <= 0L) {
                boolean dropOnTimeout = plugin.getConfigManager().getConfigSection("drop.timeout", grave)
                        .getBoolean("drop.timeout", true);
                boolean abandonEnabled = plugin.getConfigManager().getConfigSection("drop.abandon", grave)
                        .getBoolean("drop.abandon", false);

                GraveTimeoutEvent tevModern = new GraveTimeoutEvent(grave);
                plugin.getServer().getPluginManager().callEvent(tevModern);

                com.ranull.graves.event.GraveTimeoutEvent tevLegacy =
                        new com.ranull.graves.event.GraveTimeoutEvent(grave);
                plugin.getServer().getPluginManager().callEvent(tevLegacy);

                if (tevModern.isCancelled() || tevModern.isAddon()
                        || tevLegacy.isCancelled() || tevLegacy.isAddon()) {

                    plugin.debugMessage("GraveTimeoutEvent cancelled → infinite life for " + grave.getUUID(), 2);
                    grave.setTimeAliveRemaining(-1L);
                    plugin.getCacheManager().saveGrave(grave);

                } else {
                    Location loc = tevModern.hasLocation() ? tevModern.getLocation() : tevLegacy.getLocation();

                    if (loc == null || loc.getWorld() == null) {
                        plugin.debugMessage("Invalid timeout location for " + grave.getUUID(), 2);
                    } else {
                        Location anchor = loc.clone();

                        Runnable logic = () -> {
                            World world = loc.getWorld();

                            if (world == null) {
                                plugin.debugMessage("World became null for grave " + grave.getUUID(), 2);
                            } else if (!dropOnTimeout && abandonEnabled) {
                                boolean cancelled = handleGraveAbandoned(grave, loc);

                                if (cancelled) {
                                    GraveExpiredEvent expired = new GraveExpiredEvent(grave);
                                    plugin.getServer().getPluginManager().callEvent(expired);

                                    if (expired.isCancelled() || expired.isAddon()) {
                                        plugin.debugMessage("Expired cancelled — grave lives forever: " + grave.getUUID(), 2);
                                        grave.setTimeAliveRemaining(-1L);
                                        plugin.getCacheManager().saveGrave(grave);

                                    } else {
                                        plugin.debugMessage("Expired: removing grave (drop handled by removeGrave): " + grave.getUUID(), 2);

                                        sendPlayerMessage(grave, "message.timeout", loc);

                                        synchronized (graveRemoveList) {
                                            graveRemoveList.add(grave);
                                        }

                                        removeGrave(grave);
                                    }
                                }
                            } else if (dropOnTimeout) {
                                if (abandonEnabled) {
                                    boolean cancelled = handleGraveAbandoned(grave, loc);

                                    if (cancelled) {
                                        plugin.debugMessage("Timeout: removing grave " + grave.getUUID(), 2);

                                        dropGraveItems(loc, grave);
                                        dropGraveExperience(loc, grave);
                                        sendPlayerMessage(grave, "message.timeout", loc);

                                        synchronized (graveRemoveList) {
                                            graveRemoveList.add(grave);
                                        }

                                        removeGrave(grave);
                                    }
                                } else {
                                    plugin.debugMessage("Timeout: removing grave (drop handled by removeGrave): " + grave.getUUID(), 2);

                                    dropGraveItems(loc, grave);
                                    dropGraveExperience(loc, grave);
                                    sendPlayerMessage(grave, "message.timeout", loc);

                                    synchronized (graveRemoveList) {
                                        graveRemoveList.add(grave);
                                    }

                                    removeGrave(grave);
                                }

                            } else {
                                GraveExpiredEvent expired = new GraveExpiredEvent(grave);
                                plugin.getServer().getPluginManager().callEvent(expired);

                                if (expired.isCancelled() || expired.isAddon()) {
                                    plugin.debugMessage("Expired cancelled — grave lives forever: " + grave.getUUID(), 2);
                                    grave.setTimeAliveRemaining(-1L);
                                    plugin.getCacheManager().saveGrave(grave);

                                } else {
                                    plugin.debugMessage("Expired: removing grave (drop handled by removeGrave): " + grave.getUUID(), 2);

                                    sendPlayerMessage(grave, "message.timeout", loc);

                                    synchronized (graveRemoveList) {
                                        graveRemoveList.add(grave);
                                    }

                                    removeGrave(grave);
                                }
                            }
                        };

                        plugin.getChunkManager().ensureLoadedAndExecute(anchor, loc, true, true, logic);
                    }
                }
            }
        }
    }

    /**
     * Fires the grave abandoned events and performs the abandon actions.
     *
     * @param grave the grave being evaluated for abandonment
     * @param loc   the timeout location used as a fallback for messaging if no event location is provided
     */
    private boolean handleGraveAbandoned(Grave grave, Location loc) {
        GraveAbandonedEvent aevModern = new GraveAbandonedEvent(grave);
        plugin.getServer().getPluginManager().callEvent(aevModern);

        com.ranull.graves.event.GraveAbandonedEvent aevLegacy =
                new com.ranull.graves.event.GraveAbandonedEvent(grave);
        plugin.getServer().getPluginManager().callEvent(aevLegacy);

        if (aevModern.isCancelled() || aevModern.isAddon()
                || aevLegacy.isCancelled() || aevLegacy.isAddon()) {

            plugin.debugMessage("Abandon event cancelled for " + grave.getUUID(), 2);
            sendPlayerMessage(grave, "message.timeout", loc);
            return true;

        } else {
            Location abandonLoc = aevModern.hasLocation() ? aevModern.getLocation() : aevLegacy.getLocation();
            sendPlayerMessage(grave, "message.grave-abandoned", abandonLoc != null ? abandonLoc : loc);
            abandonGrave(grave);
            return false;
        }
    }

    /**
     * Utility to send a message to the grave owner if they're online.
     *
     * @param grave      the grave whose owner should be notified
     * @param messageKey the message key to resolve from messages configuration
     * @param location   the relevant location to include with the message
     */
    private void sendPlayerMessage(Grave grave, String messageKey, Location location) {
        if (grave.getOwnerType() == EntityType.PLAYER && grave.getOwnerUUID() != null) {
            Player player = plugin.getServer().getPlayer(grave.getOwnerUUID());
            if (player != null && player.isOnline()) {
                plugin.getEntityManager().sendMessage(messageKey, player, location, grave);
            }
        }
    }

    /**
     * Processes all chunks to handle entities and blocks within them.
     *
     * @param entityDataRemoveList the list to which entity data to be removed will be added.
     * @param blockDataRemoveList  the list to which block data to be removed will be added.
     */
    private void processChunks(List<EntityData> entityDataRemoveList, List<BlockData> blockDataRemoveList) {
        Collection<ChunkData> chunks = plugin.getCacheManager().getChunkMap().values();
        for (ChunkData chunkData : chunks) {
            Location anchor = new Location(chunkData.getWorld(), chunkData.getX() << 4, 0.0D, chunkData.getZ() << 4);
            if (plugin.getVersionManager().isFolia()) {
                plugin.getSchedulerManager().execute(anchor, () -> {
                    if (!chunkData.isLoaded()) return;

                    processEntityData(chunkData, entityDataRemoveList, anchor);
                    processBlockData(chunkData, blockDataRemoveList);
                });
            } else {
                if (!chunkData.isLoaded()) return;

                processEntityData(chunkData, entityDataRemoveList, anchor);
                processBlockData(chunkData, blockDataRemoveList);
            }
        }
    }

    /**
     * Ticks all holograms separately from chunk processing.
     *
     * No chunk region scheduling happens here.
     * Each hologram update schedules itself on the hologram entity's region thread
     * inside processHologramData().
     */
    private void processHologramDataTick(List<EntityData> entityDataRemoveList) {
        Collection<ChunkData> chunks = plugin.getCacheManager().getChunkMap().values();

        for (ChunkData chunkData : chunks) {
            if (chunkData == null || !chunkData.isLoaded()) continue;

            Collection<EntityData> snapshot;
            try {
                snapshot = new ArrayList<>(chunkData.getEntityDataMap().values());
            } catch (Throwable ignored) {
                continue;
            }

            for (EntityData entityData : snapshot) {
                if (!(entityData instanceof HologramData hologramData)) continue;

                UUID graveId = hologramData.getUUIDGrave();
                if (graveId == null) continue;

                if (!plugin.getCacheManager().getGraveMap().containsKey(graveId)) {
                    entityDataRemoveList.add(hologramData);
                    continue;
                }

                processHologramData(hologramData, entityDataRemoveList);
            }
        }
    }

    /**
     * Removes expired graves, entities, and blocks from the system.
     *
     * @param graveRemoveList       the list of graves to be removed.
     * @param entityDataRemoveList  the list of entity data to be removed.
     * @param blockDataRemoveList   the list of block data to be removed.
     */
    private void removeExpiredElements(List<Grave> graveRemoveList, List<EntityData> entityDataRemoveList, List<BlockData> blockDataRemoveList) {
        List<Grave> gravesSnapshot = new ArrayList<>(graveRemoveList);
        List<EntityData> entitySnapshot = new ArrayList<>(entityDataRemoveList);
        List<BlockData> blockSnapshot = new ArrayList<>(blockDataRemoveList);

        graveRemoveList.clear();
        entityDataRemoveList.clear();
        blockDataRemoveList.clear();

        for (Grave grave : gravesSnapshot) {
            plugin.debugMessage("Removing grave: " + grave.getUUID(), 2);

            Location graveLoc = null;
            try {
                graveLoc = grave.getLocationDeath();
            } catch (Throwable ignored) {
                // ignored
            }

            if (graveLoc != null && graveLoc.getWorld() != null) {
                Location anchor = new Location(graveLoc.getWorld(), graveLoc.getX(), graveLoc.getY(), graveLoc.getZ());
                plugin.getSchedulerManager().execute(anchor, () -> removeGrave(grave));
            } else {
                plugin.getSchedulerManager().runTask(() -> removeGrave(grave));
            }
        }

        for (EntityData entityData : entitySnapshot) {
            if (entityData == null) {
                plugin.debugMessage("Attempted to remove null EntityData", 2);
                continue;
            }

            Location entityLoc = null;
            try {
                entityLoc = entityData.getLocation();
            } catch (Throwable ignored) {
            }

            if (entityLoc != null && entityLoc.getWorld() != null) {
                Location anchor = new Location(entityLoc.getWorld(), entityLoc.getX(), entityLoc.getY(), entityLoc.getZ());
                plugin.getSchedulerManager().execute(anchor, () -> removeEntityData(entityData));
            } else {
                plugin.getSchedulerManager().runTask(() -> removeEntityData(entityData));
            }
        }

        for (BlockData blockData : blockSnapshot) {
            Location blockLoc = null;
            try {
                blockLoc = blockData.getLocation();
            } catch (Throwable ignored) {
            }

            if (blockLoc != null && blockLoc.getWorld() != null) {
                Location anchor = new Location(blockLoc.getWorld(), blockLoc.getX(), blockLoc.getY(), blockLoc.getZ());
                plugin.getSchedulerManager().execute(anchor, () -> plugin.getBlockManager().removeBlock(blockData));
            } else {
                plugin.getSchedulerManager().runTask(() -> plugin.getBlockManager().removeBlock(blockData));
            }
        }

        if (plugin.getVersionManager().isFolia()) {
            plugin.getSchedulerManager().runTask(() -> plugin.getGUIManager().refreshMenusSafely());

        } else {
            plugin.getSchedulerManager().runTask(() -> plugin.getGUIManager().refreshMenus());
        }
    }

    /**
     * Processes the entity data within the given chunk.
     *
     * @param chunkData             the data of the chunk being processed.
     * @param entityDataRemoveList  the list to which entity data to be removed will be added.
     * @param location              the location representing the chunk coordinates.
     */
    private void processEntityData(ChunkData chunkData, List<EntityData> entityDataRemoveList, Location location) {
        try {
            Collection<EntityData> values = chunkData.getEntityDataMap().values();

            for (EntityData entityData : new ArrayList<>(values)) {
                if (entityData == null) {
                    plugin.debugMessage("Encountered null EntityData while processing chunk at coordinates: (" + chunkData.getX() + ", " + chunkData.getZ() + ").", 2);
                    continue;
                }

                UUID graveId = entityData.getUUIDGrave();
                boolean hasGrave = graveId != null && plugin.getCacheManager().getGraveMap().containsKey(graveId);

                if (!hasGrave) {
                    entityDataRemoveList.add(entityData);
                }
            }
        } catch (ArrayIndexOutOfBoundsException ignored) {
        }
    }

    /**
     * Processes hologram data within the chunk.
     *
     * @param hologramData         the hologram data to be processed.
     * @param entityDataRemoveList the list to which hologram data to be removed will be added.
     */
    private void processHologramData(HologramData hologramData, List<EntityData> entityDataRemoveList) {
        UUID graveUuid = hologramData.getUUIDGrave();
        if (graveUuid == null) return;

        Grave grave = plugin.getCacheManager().getGraveMap().get(graveUuid);
        if (grave == null) return;

        Entity target = plugin.getServer().getEntity(hologramData.getUUIDEntity());
        if (target == null) {
            plugin.debugMessage("Failed to update target for " + hologramData.getUUIDEntity() + " for grave " + grave.getUUID() + ". Holograms will not update or may linger in the world.", 2);
            return;
        }

        plugin.getSchedulerManager().execute(target, () -> {
            try {
                if (!target.isValid()) {
                    synchronized (entityDataRemoveList) {
                        entityDataRemoveList.add(hologramData);
                    }
                    return;
                }

                Grave g = plugin.getCacheManager().getGraveMap().get(graveUuid);
                if (g == null) {
                    synchronized (entityDataRemoveList) {
                        entityDataRemoveList.add(hologramData);
                    }
                    return;
                }

                Location death = g.getLocationDeath();
                if (death == null || death.getWorld() == null) return;

                double offsetX = plugin.getConfigManager().getConfigSection("hologram.offset.x", g).getDouble("hologram.offset.x");
                double offsetY = plugin.getConfigManager().getConfigSection("hologram.offset.y", g).getDouble("hologram.offset.y");
                double offsetZ = plugin.getConfigManager().getConfigSection("hologram.offset.z", g).getDouble("hologram.offset.z");
                boolean marker = plugin.getConfigManager().getConfigSection("hologram.marker", g).getBoolean("hologram.marker");
                double lineHeight = plugin.getConfigManager().getConfigSection("hologram.height-line", g).getDouble("hologram.height-line", 0.28D);

                List<String> cfgLines = new ArrayList<>(
                        plugin.getConfigManager().getConfigSection("hologram.line", g).getStringList("hologram.line")
                );
                if (cfgLines.isEmpty()) return;

                Location base = LocationUtil.roundLocation(death).add(offsetX + 0.5, offsetY + (marker ? 0.49 : -0.49), offsetZ + 0.5);

                if (plugin.getVersionManager().isHasTextDisplays()) {
                    plugin.getTextDisplayManager().updateTextDisplay(target, cfgLines, lineHeight, base, g);
                    return;
                }

                List<String> lineListReversed = new ArrayList<>(cfgLines);
                Collections.reverse(lineListReversed);

                int lineIndex = hologramData.getLine();
                if (lineIndex < 0 || lineIndex >= lineListReversed.size()) {
                    synchronized (entityDataRemoveList) {
                        entityDataRemoveList.add(hologramData);
                    }
                    return;
                }

                Location expectedLineLoc = base.clone().add(0.0D, (lineIndex + 1) * lineHeight, 0.0D);

                try {
                    Location cur = target.getLocation();
                    if (cur.getWorld() != null && expectedLineLoc.getWorld() != null && cur.getWorld().equals(expectedLineLoc.getWorld())) {
                        double dx = cur.getX() - expectedLineLoc.getX();
                        double dy = cur.getY() - expectedLineLoc.getY();
                        double dz = cur.getZ() - expectedLineLoc.getZ();
                        if ((dx * dx + dy * dy + dz * dz) > 0.0001D) {
                            CompatibilityTeleport.teleportSafely(target, expectedLineLoc, plugin);
                        }
                    }
                } catch (Throwable t) {
                    plugin.debugMessage("Failed to get Target Location for grave " + g.getUUID() + ". Holograms will not update. \n" + Arrays.toString(t.getStackTrace()), 2);
                }

                String lineTextRaw = lineListReversed.get(lineIndex);
                String parsed = StringUtil.parseString(lineTextRaw, expectedLineLoc, g, plugin);

                if (plugin.getIntegrationManager().hasMiniMessage()) {
                    target.setCustomName(MiniMessage.parseString(parsed));
                } else {
                    target.setCustomName(parsed);
                }

            } catch (Throwable t) {
                synchronized (entityDataRemoveList) {
                    entityDataRemoveList.add(hologramData);
                }
            }
        });
    }

    /**
     * Processes the block data within the given chunk.
     *
     * @param chunkData             the data of the chunk being processed.
     * @param blockDataRemoveList   the list to which block data to be removed will be added.
     */
    private void processBlockData(ChunkData chunkData, List<BlockData> blockDataRemoveList) {
        try {
            Collection<BlockData> values = chunkData.getBlockDataMap().values();

            for (BlockData blockData : new ArrayList<>(values)) {
                if (blockData == null) {
                    continue;
                }

                Location loc = blockData.getLocation();
                if (loc == null || loc.getWorld() == null) {
                    blockDataRemoveList.add(blockData);
                    continue;
                }

                UUID graveId = blockData.getGraveUUID();
                boolean hasGrave = graveId != null && plugin.getCacheManager().getGraveMap().containsKey(graveId);

                if (hasGrave) {
                    Grave grave = plugin.getCacheManager().getGraveMap().get(graveId);
                    graveParticle(loc, grave);
                } else {
                    blockDataRemoveList.add(blockData);
                }
            }
        } catch (ArrayIndexOutOfBoundsException ignored) {
            // ignored
        }
    }

    /**
     * Unloads all open grave inventories for online players.
     */
    @SuppressWarnings("ConstantConditions")
    public void unload() {
        for (Player player : new ArrayList<>(plugin.getServer().getOnlinePlayers())) {
            Runnable closer = () -> closeGraveInventories(player);

            try {
                if (plugin.getSchedulerManager().isEntityThread(player)) {
                    closer.run();
                } else {
                    plugin.getSchedulerManager().execute(player, closer);
                }
            } catch (Throwable ignored) {
                // Scheduler unavailable (plugin or server is shutting down);
                // the server closes open inventories when the player disconnects.
            }
        }
    }

    /**
     * Closes any grave, grave list or grave menu inventory the player has open.
     * Must run on the player's owning scheduler.
     */
    private void closeGraveInventories(Player player) {
        InventoryView view = player.getOpenInventory();
        if (view == null) {
            return;
        }

        Inventory topInventory = CompatibilityInventoryView.getTopInventory(view);
        if (topInventory == null) {
            return;
        }

        InventoryHolder inventoryHolder = topInventory.getHolder();
        if (inventoryHolder == null) {
            return;
        }

        try {
            if (inventoryHolder instanceof Grave
                    || inventoryHolder instanceof GraveList
                    || inventoryHolder instanceof GraveMenu) {
                player.closeInventory();
            }
        } catch (Exception ignored) {
            // ignore any platform-specific edge cases
        }
    }

    /**
     * Toggles the protection state of a grave.
     *
     * @param grave the grave to toggle protection for.
     */
    public void toggleGraveProtection(Grave grave) {
        boolean currentProtection = grave.getProtection();
        long protectionRemaining = grave.getTimeProtectionRemaining();

        grave.setProtection(!currentProtection);
        plugin.getDataManager().updateGrave(grave, "protection", grave.getProtection() ? 1 : 0);

        if (protectionRemaining == -1L) {
            plugin.debugMessage("Grave " + grave.getUUID() + " has infinite protection, skipping protection remaining handling.", 2);
            return;
        }

        if (currentProtection) {
            GraveProtectionExpiredEvent modern = new GraveProtectionExpiredEvent(grave);
            plugin.getServer().getPluginManager().callEvent(modern);

            com.ranull.graves.event.GraveProtectionExpiredEvent legacy = new com.ranull.graves.event.GraveProtectionExpiredEvent(grave);
            plugin.getServer().getPluginManager().callEvent(legacy);

            boolean cancelled = modern.isCancelled() || legacy.isCancelled();
            boolean addon = modern.isAddon() || legacy.isAddon();

            if (cancelled && !addon) {
                grave.setProtection(true);
                plugin.debugMessage("GraveProtectionExpiredEvent called for grave: " + grave.getUUID(), 2);
                plugin.getDataManager().updateGrave(grave, "protection", 1);
                grave.setTimeProtection(-1L);
            } else if (!cancelled && !addon) {
                plugin.debugMessage("Grave protection expired for grave: " + grave.getUUID(), 1);
                plugin.getDataManager().updateGrave(grave, "protection", grave.getProtection() ? 1 : 0);
            }
        }
    }

    /**
     * Abandons a grave.
     *
     * @param grave the grave to abandon.
     */
    public void abandonGrave(Grave grave) {
        grave.setAbandoned(true);

        if (plugin.getConfigManager().getConfigSection("drop.abandon-lose-experience", grave).getBoolean("drop.abandon-lose-experience", true)) {
            grave.setExperience(0);
        }

        grave.setTimeProtection(0);
        grave.setTimeCreation(System.currentTimeMillis());
        grave.setTimeAlive(-1L);
        grave.setTimeAliveRemaining(-1L);
        grave.setOwnerName("Abandoned");
        grave.setOwnerDisplayName("Abandoned");
        grave.setOwnerTexture("eyJ0ZXh0dXJlcyI6eyJTS0lOIjp7InVybCI6Imh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvZTYxZjFmY2Q0MmY0OGNhNTFmOWRhN2M1NWI3MmYzNWE4MjZlNzViNmEwMjA0OGExZGVhNWQ3MTE5YmM5Y2Q2OSJ9fX0=");

        plugin.getDataManager().saveGrave(grave);
    }
    /**
     * Spawns particle effects around a grave.
     * <p>
     * Folia-compatible: the actual particle spawning is scheduled on the correct
     * region thread via the GravesX scheduler using the provided location.
     * </p>
     *
     * @param location the location of the grave.
     * @param grave    the grave to spawn particles for.
     */
    public void graveParticle(Location location, Grave grave) {
        // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
        if (!plugin.getVersionManager().hasParticle()
                || location == null
                || location.getWorld() == null
                || !plugin.getConfigManager().getConfigSection("particle.enabled", grave).getBoolean("particle.enabled")) {
            return;
        }

        Particle particle = plugin.getVersionManager().getParticleForVersion("REDSTONE");

        String configuredType = plugin.getConfigManager().getConfigSection("particle.type", grave).getString("particle.type");
        if (configuredType != null && !configuredType.isEmpty()) {
            try {
                particle = plugin.getVersionManager().getParticleForVersion(configuredType);
            } catch (IllegalArgumentException ignored) {
                plugin.debugMessage(configuredType + " is not a Particle ENUM", 1);
                plugin.getLogger().severe("The Particle ENUM/INSTANCE " + configuredType + " is not valid. Update \"particle.type\" in grave.yml");
                return;
            }
        }

        int count = plugin.getConfigManager().getConfigSection("particle.count", grave).getInt("particle.count");
        double offX = plugin.getConfigManager().getConfigSection("particle.offset.x", grave).getDouble("particle.offset.x");
        double offY = plugin.getConfigManager().getConfigSection("particle.offset.y", grave).getDouble("particle.offset.y");
        double offZ = plugin.getConfigManager().getConfigSection("particle.offset.z", grave).getDouble("particle.offset.z");

        Location anchor = location.clone().add(offX + 0.5D, offY + 0.5D, offZ + 0.5D);
        if (anchor.getWorld() == null) {
            return;
        }

        Particle finalParticle = particle;
        plugin.getSchedulerManager().execute(anchor, () -> {
            try {
                org.bukkit.World world = anchor.getWorld();
                if (world == null) {
                    return;
                }

                switch (finalParticle.name()) {
                    case "BLOCK":
                    case "BLOCK_CRUMBLE":
                    case "BLOCK_MARKER":
                    case "DUST_PILLAR":
                    case "FALLING_DUST": {
                        BlockData gravesBD = plugin.getParticleManager().getGravesBlockData(grave, anchor);
                        try {
                            world.spawnParticle(finalParticle, anchor, count, gravesBD);
                            break;
                        } catch (IllegalArgumentException badType) {
                            org.bukkit.block.data.BlockData bukkitBD = plugin.getParticleManager().toBukkitBlockData(gravesBD);
                            if (bukkitBD != null) {
                                world.spawnParticle(finalParticle, anchor, count, bukkitBD);
                            } else {
                                world.spawnParticle(finalParticle, anchor, count);
                            }
                        }
                        break;
                    }

                    case "DUST":
                    case "REDSTONE": {
                        int sizeInt = plugin.getConfigManager().getConfigSection("particle.dust-size", grave).getInt("particle.dust-size");
                        float size = (float) sizeInt;
                        Color color = plugin.getParticleManager().safeColor(
                                plugin.getConfigManager().getConfigSection("particle.dust-color", grave).getString("particle.dust-color", "RED"),
                                Color.RED
                        );
                        try {
                            world.spawnParticle(finalParticle, anchor, count, new Particle.DustOptions(color, size));
                        } catch (IllegalArgumentException e) {
                            world.spawnParticle(finalParticle, anchor, count, 1);
                        }
                        break;
                    }

                    case "DUST_COLOR_TRANSITION": {
                        float size = (float) plugin.getConfigManager().getConfigSection("particle.dust-size", grave)
                                .getDouble("particle.dust-size", 1.0D);
                        Color from = plugin.getParticleManager().safeColor(
                                plugin.getConfigManager().getConfigSection("particle.dust.from-color", grave).getString("particle.dust.from-color", "WHITE"),
                                Color.WHITE
                        );
                        Color to = plugin.getParticleManager().safeColor(
                                plugin.getConfigManager().getConfigSection("particle.dust.to-color", grave).getString("particle.dust.to-color", "RED"),
                                Color.RED
                        );
                        Particle.DustTransition transition = new Particle.DustTransition(from, to, size);
                        world.spawnParticle(finalParticle, anchor, count, transition);
                        break;
                    }

                    case "ENTITY_EFFECT":
                    case "TINTED_LEAVES": {
                        Color tint = plugin.getParticleManager().safeColor(
                                plugin.getConfigManager().getConfigSection("particle.color", grave).getString("particle.color", "WHITE"),
                                Color.WHITE
                        );
                        try {
                            world.spawnParticle(finalParticle, anchor, count, tint);
                        } catch (java.lang.IllegalArgumentException ex) {
                            world.spawnParticle(finalParticle, anchor, count);
                        }
                        break;
                    }

                    case "ITEM": {
                        ItemStack stack = plugin.getParticleManager().parseItemStack(grave);
                        if (stack != null) {
                            world.spawnParticle(finalParticle, anchor, count, stack);
                        } else {
                            world.spawnParticle(finalParticle, anchor, count);
                        }
                        break;
                    }

                    case "SCULK_CHARGE": {
                        float charge = (float) plugin.getConfigManager().getConfigSection("particle.sculk-charge", grave).getDouble("particle.sculk-charge", 1.0D);
                        try {
                            world.spawnParticle(finalParticle, anchor, count, charge);
                        } catch (java.lang.IllegalArgumentException ex) {
                            world.spawnParticle(finalParticle, anchor, count);
                        }
                        break;
                    }

                    case "SHRIEK": {
                        int delay = plugin.getConfigManager().getConfigSection("particle.shriek-delay", grave).getInt("particle.shriek-delay", 1);
                        try {
                            world.spawnParticle(finalParticle, anchor, count, delay);
                        } catch (IllegalArgumentException ex) {
                            world.spawnParticle(finalParticle, anchor, count, 1);
                        }
                        break;
                    }

                    case "TRAIL": {
                        Object trail = plugin.getParticleManager().parseTrailData(plugin, grave);
                        if (trail != null) {
                            try {
                                world.spawnParticle(finalParticle, anchor, count, trail);
                                break;
                            } catch (IllegalArgumentException ex) {
                                plugin.debugMessage("TRAIL data not supported: " + ex.getMessage(), 2);
                            }
                        }
                        world.spawnParticle(finalParticle, anchor, count);
                        break;
                    }

                    case "VIBRATION": {
                        String mode = plugin.getConfigManager().getConfigSection("particle.vibration.mode", grave).getString("particle.vibration.mode", "single").toLowerCase(java.util.Locale.ROOT);

                        if ("bounce".equals(mode)) {
                            plugin.getParticleManager().spawnVibrationBounce(plugin, anchor, grave, finalParticle, count);
                        } else {
                            Vibration vib = plugin.getParticleManager().buildVibrationSingle(plugin, anchor, grave);
                            if (vib != null) {
                                world.spawnParticle(finalParticle, anchor, count, vib);
                            } else {
                                world.spawnParticle(finalParticle, anchor, count);
                            }
                        }
                        break;
                    }

                    default: {
                        try {
                            world.spawnParticle(finalParticle, anchor, count);
                        } catch (java.lang.IllegalArgumentException e) {
                            world.spawnParticle(finalParticle, anchor, count, 0, 0, 0, 0);
                        }
                        break;
                    }
                }
            } catch (java.lang.Throwable t) {
                plugin.debugMessage("Particle spawn failed for " + finalParticle + ": " + t.getMessage(), 2);
            }
        });
    }

    /**
     * Removes the oldest grave.
     *
     * @param livingEntity the entity whose oldest grave should be removed
     */
    public void removeOldestGrave(LivingEntity livingEntity) {
        if (livingEntity == null) {
            return;
        }

        Grave toDel = plugin.getCacheManager().getOldestGrave(livingEntity.getUniqueId());
        if (toDel == null) {
            return;
        }

        Location deathLoc = toDel.getLocationDeath();
        if (deathLoc == null || deathLoc.getWorld() == null) {
            removeGrave(toDel);
            return;
        }

        plugin.getChunkManager().ensureLoadedAndExecute(deathLoc, deathLoc, true, false, () -> {
            if (plugin.getConfigManager().getConfigSection("drop.timeout", toDel).getBoolean("drop.timeout", true)) {
                dropGraveItems(deathLoc, toDel);
                dropGraveExperience(deathLoc, toDel);
            }
            removeGrave(toDel);
        });
    }

    /**
     * Drops items from a grave.
     *
     * @param grave the grave that should drop items
     */
    public void dropAllFromGrave(Grave grave) {
        Location loc = grave.getLocationDeath();

        World w = loc.getWorld();

        List<ItemStack> items = grave.getInventoryItemStack();
        if (items != null) {
            for (ItemStack is : items) {
                if (is == null || is.getType() == Material.AIR || is.getAmount() <= 0) continue;
                w.dropItemNaturally(loc, is.clone());
            }
            try { items.clear(); } catch (Throwable ignored) {}
        }

        Map<EquipmentSlot, ItemStack> equip = grave.getEquipmentMap();
        if (equip != null) {
            for (ItemStack is : equip.values()) {
                if (is == null || is.getType() == Material.AIR || is.getAmount() <= 0) continue;
                w.dropItemNaturally(loc, is.clone());
            }
            try { equip.clear(); } catch (Throwable ignored) {}
        }
    }

    /**
     * Claims the loot completion of a grave. Only the first caller for a grave gets {@code true};
     * it must run the loot actions, or call {@link #releaseLootClaim(Grave)} if it does not.
     *
     * @param grave the grave being looted.
     * @return {@code true} if the caller now owns the loot completion.
     */
    public boolean tryClaimLoot(Grave grave) {
        return lootedGraves.add(grave);
    }

    /**
     * Releases a loot claim that did not complete (for example a cancelled loot event),
     * so the grave can be looted again later.
     *
     * @param grave the grave whose claim to release.
     */
    public void releaseLootClaim(Grave grave) {
        lootedGraves.remove(grave);
    }

    /**
     * Records the player as the most recent one to take an item out of the grave.
     *
     * @param grave  the grave.
     * @param player the player who took an item.
     */
    public void recordLooter(Grave grave, Player player) {
        graveLooters.put(grave, player.getUniqueId());
    }

    /**
     * @param grave the grave.
     * @return the online player who most recently took an item out of the grave, or {@code null}
     *         if none was recorded or that player is offline.
     */
    @Nullable
    public Player getLooter(Grave grave) {
        UUID looter = graveLooters.get(grave);
        return looter != null ? plugin.getServer().getPlayer(looter) : null;
    }

    /**
     * Removes a grave and its associated data.
     *
     * @param grave the grave to remove.
     */
    public void removeGrave(Grave grave) {
        if (grave == null) return;

        plugin.debugMessage("Starting removal of grave: " + grave.getUUID(), 1);

        Location anchor = null;
        try { anchor = grave.getLocationDeath(); } catch (Throwable ignored) {}

        final Location finalAnchor = anchor;

        Runnable work = () -> {
            try {
                try { closeGrave(grave); } catch (Throwable ignored) {}

                String providerId = null;
                try { providerId = grave.getProviderId(); } catch (Throwable ignored) {}

                boolean removedByProvider = false;

                if (providerId != null && !providerId.isBlank()) {
                    GraveProvider matched = RegisterGraveProviders.getById(providerId);
                    if (matched != null) {
                        try {
                            removeWithProvider(finalAnchor, grave, matched);
                            removedByProvider = true;
                        } catch (Throwable t) {
                            plugin.getLogger().warning("Provider removal failed for provider_id='" + providerId
                                    + "' grave=" + grave.getUUID() + ": " + t.getMessage());
                        }
                    } else {
                        plugin.getLogger().warning("provider_id='" + providerId + "' set for grave " + grave.getUUID()
                                + " but no matching GraveProvider is registered. Skipping provider removal.");
                    }
                }

                try {
                    if (plugin.getIntegrationManager().hasMultiPaper()) {
                        plugin.getIntegrationManager().getMultiPaper().notifyGraveRemoval(grave);
                    }
                } catch (Throwable ignored) {}

                if (!removedByProvider) {
                    try {
                        if (plugin.getIntegrationManager().hasFurnitureLib()) {
                            plugin.getIntegrationManager().getFurnitureLib().removeFurniture(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasFurnitureEngine()) {
                            plugin.getLogger().warning("You have FurnitureEngine enabled.");
                            plugin.getIntegrationManager().getFurnitureEngine().removeFurniture(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasItemsAdder()) {
                            plugin.getIntegrationManager().getItemsAdder().removeFurniture(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasOraxen()) {
                            plugin.getIntegrationManager().getOraxen().removeFurniture(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasNexo()) {
                            plugin.getIntegrationManager().getNexo().removeFurniture(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasPlayerNPC()) {
                            plugin.getIntegrationManager().getPlayerNPC().removeCorpse(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasMannequins()) {
                            plugin.getIntegrationManager().getMannequins().removeCorpse(grave);
                        }
                    } catch (Throwable ignored) {}

                    try {
                        if (plugin.getIntegrationManager().hasFancyNpcs()) {
                            plugin.getIntegrationManager().getFancyNpcs().removeCorpse(grave);
                        }
                    } catch (Throwable ignored) {}
                }

                try { plugin.getBlockManager().removeBlock(grave); } catch (Throwable ignored) {}
                try { plugin.getHologramManager().removeHologram(grave); } catch (Throwable ignored) {}
                try { plugin.getEntityManager().removeEntity(grave); } catch (Throwable ignored) {}

                try {
                    if (finalAnchor != null && finalAnchor.getWorld() != null) {
                        String matName = plugin.getConfigManager()
                                .getConfigSection("block.material", grave)
                                .getString("block.material", "PLAYER_HEAD");

                        Material configured = null;
                        try { configured = Material.valueOf(matName); } catch (Throwable ignored) {}

                        if (configured != null && finalAnchor.getBlock().getType() == configured) {
                            finalAnchor.getBlock().setType(Material.AIR);
                        }
                    }
                } catch (Throwable ignored) {}

                try {
                    plugin.getDataManager().removeGrave(grave);
                } catch (Throwable t) {
                    plugin.getLogger().warning("DataManager removeGrave failed for " + grave.getUUID() + ": " + t.getMessage());
                }

                try {
                    if (!plugin.getCacheManager().isCacheDisabled()) {
                        plugin.getCacheManager().getGraveMap().remove(grave.getUUID());
                    }
                    plugin.debugMessage("Grave " + grave.getUUID() + " removed from cache", 1);
                } catch (Throwable ignored) {}

                try {
                    if (plugin.getConfigManager().getConfigSection("grave.check-missing-graves", grave).getBoolean("grave.check-missing-graves", false)) {
                        knownGraves.remove(grave.getUUID());
                    }
                } catch (Throwable ignored) {}

            } catch (Throwable t) {
                plugin.getLogger().warning("Error while removing grave " + grave.getUUID() + ": " + t.getMessage());
            }
        };

        if (anchor != null && anchor.getWorld() != null) {
            plugin.getSchedulerManager().execute(anchor, work);
        } else {
            plugin.getSchedulerManager().runTask(work);
        }
    }

    /**
     * Provider removal helper with verification + logging.
     */
    private void removeWithProvider(Location anchor, Grave grave, GraveProvider p) {
        try {
            p.remove(grave);

            boolean stillPlaced = false;
            try {
                stillPlaced = p.isPlaced(grave);
            } catch (Throwable t) {
                plugin.getLogger().warning("[CustomGraveProvider " + p.id() + " (order=" + p.order() + ")] isPlaced() threw after remove(): " + t.getMessage());
                return;
            }

            if (!stillPlaced) {
                plugin.debugMessage("[CustomGraveProvider " + p.id() + " (order=" + p.order() + ")] removed successfully.", 1);
                return;
            }

            plugin.debugMessage("[CustomGraveProvider " + p.id() + " (order=" + p.order() + ")] remove() returned without error, but isPlaced=true at " + anchor + ". Assuming removal is pending or isPlaced() is conservative.", 2);

        } catch (Throwable t) {
            plugin.getLogger().warning("[CustomGraveProvider " + p.id() + " (order=" + p.order() + ")] remove() failed: " + t.getMessage());
            plugin.logStackTrace(t);
        }
    }

    /**
     * Removes entity data associated with a grave.
     *
     * @param entityData the entity data to remove.
     */
    public void removeEntityData(EntityData entityData) {
        if (entityData == null || entityData.getType() == null) {
            plugin.debugMessage("Attempted to remove null entity data. This is not a bug", 3);
            return;
        }

        Location anchor = null;
        try {
            anchor = entityData.getLocation();
        } catch (java.lang.Throwable ignored) {
        }

        Runnable work = () -> {
            switch (entityData.getType()) {
                case FURNITURELIB: {
                    plugin.getIntegrationManager().getFurnitureLib().removeEntityData(entityData);
                    break;
                }
                case FURNITUREENGINE: {
                    plugin.getIntegrationManager().getFurnitureEngine().removeEntityData(entityData);
                    break;
                }
                case ITEMSADDER: {
                    plugin.getIntegrationManager().getItemsAdder().removeEntityData(entityData);
                    break;
                }
                case ORAXEN: {
                    plugin.getIntegrationManager().getOraxen().removeEntityData(entityData);
                    break;
                }
                case NEXO: {
                    plugin.getIntegrationManager().getNexo().removeEntityData(entityData);
                    break;
                }
                case PLAYERNPC: {
                    plugin.getIntegrationManager().getPlayerNPC().removeEntityData(entityData);
                    break;
                }
                case CRAFTENGINE: {
                    plugin.getIntegrationManager().getCraftEngine().removeFurniture(entityData);
                    break;
                }
                case CUSTOM: {
                    UUID graveId = null;
                    try { graveId = entityData.getUUIDGrave(); } catch (Throwable ignored) {}

                    String providerId = null;
                    if (graveId != null) {
                        Grave g = plugin.getCacheManager().getGraveMap().get(graveId);
                        if (g != null) {
                            try { providerId = g.getProviderId(); } catch (Throwable ignored) {}
                        }
                    }

                    if (providerId != null && !providerId.isBlank()) {
                        GraveProvider p = RegisterGraveProviders.getById(providerId);
                        if (p != null) {
                            try {
                                if (p.supports(entityData) && p.removeEntityData(entityData)) {
                                    return;
                                }
                            } catch (Throwable t) {
                                plugin.getLogger().warning("[CustomGraveProvider " + providerId + "] removeEntityData() failed: " + t.getMessage());
                                plugin.logStackTrace(t);
                            }
                        }
                        break;
                    }

                    List<GraveProvider> providers = RegisterGraveProviders.getAll();
                    if (providers.isEmpty()) {
                        break;
                    }

                    for (GraveProvider p : providers) {
                        if (p == null) {
                            continue;
                        }
                    }
                    break;
                }
                default: {
                    // no-op
                    break;
                }
            }

            Grave grave = plugin.getCacheManager().getGraveMap().get(entityData.getUUIDGrave());

            plugin.getHologramManager().removeHologram(grave);
        };

        if (anchor != null && anchor.getWorld() != null) {
            plugin.getSchedulerManager().execute(anchor, work);
        } else {
            plugin.getSchedulerManager().runTask(work);
        }
    }

    /**
     * Closes any open inventories associated with a grave.
     *
     * @param grave the grave to close inventories for.
     */
    @SuppressWarnings("ConstantConditions")
    public void closeGrave(Grave grave) {
        Inventory inv = grave.getInventory();
        if (inv != null) {
            List<HumanEntity> inventoryViewers = inv.getViewers();

            for (HumanEntity humanEntity : new ArrayList<>(inventoryViewers)) {
                try {
                    inv.getViewers().remove(humanEntity);
                } catch (Throwable ignored) {
                    // Defensive: some platforms may throw here
                }
                try {
                    humanEntity.closeInventory();
                } catch (Throwable ignored) {
                    // Defensive: ensure we don't break the loop
                }
                plugin.debugMessage("Closing grave inventory " + grave.getUUID() + " on viewer " + humanEntity.getName(), 1);
            }
        }

        for (Player player : plugin.getServer().getOnlinePlayers()) {
            InventoryView view = player.getOpenInventory();
            if (view == null) {
                continue;
            }

            Inventory topInventory = CompatibilityInventoryView.getTopInventory(view);
            if (topInventory == null) {
                continue;
            }

            InventoryHolder inventoryHolder = topInventory.getHolder();
            if (inventoryHolder instanceof GraveMenu graveMenu) {
                if (graveMenu.getGrave() != null
                        && graveMenu.getGrave().getUUID().equals(grave.getUUID())) {
                    player.closeInventory();
                    plugin.debugMessage("Closing grave inventory " + grave.getUUID() + " on viewer " + player.getName(), 1);
                }
            }
        }
    }

    /**
     * Creates a new grave for the specified entity and list of item stacks.
     *
     * @param entity        the entity to create the grave for.
     * @param itemStackList the list of item stacks to be included in the grave.
     * @return the created grave.
     */
    public Grave createGrave(Entity entity, List<ItemStack> itemStackList) {
        return createGrave(entity, itemStackList, plugin.getConfigManager().getPermissionList(entity));
    }

    /**
     * Creates a new grave for the specified entity, list of item stacks, and permissions.
     *
     * @param entity          the entity to create the grave for.
     * @param itemStackList   the list of item stacks to be included in the grave.
     * @param permissionList  the list of permissions associated with the grave.
     * @return the created grave.
     */
    public Grave createGrave(Entity entity, List<ItemStack> itemStackList, List<String> permissionList) {
        Grave grave = new Grave(java.util.UUID.randomUUID());

        String entityName = plugin.getEntityManager().getEntityName(entity);
        UUID ownerUUID = entity.getUniqueId();
        String ownerName = entityName;
        String displayName = entity.getCustomName();

        if (entity instanceof Player player) {
            displayName = player.getDisplayName();
            if (plugin.getIntegrationManager().hasFloodgate()) {
                ownerUUID = plugin.getIntegrationManager().getFloodgate().getCorrectUniqueId(player);
                ownerName = plugin.getIntegrationManager().getFloodgate().getCorrectUsername(player);
            } else {
                ownerName = player.getName();
            }
        }

        grave.setOwnerType(entity.getType());
        grave.setOwnerName(ownerName);
        grave.setOwnerNameDisplay(displayName);
        grave.setOwnerUUID(ownerUUID);

        Location baseLocation = entity.getLocation().clone();
        String rawTitle = plugin.getLanguageManager().get(entity instanceof Player player ? player : null, "message.gui.title");
        String parsedTitle = StringUtil.parseString(rawTitle, entity, baseLocation, grave, plugin);
        String storageModeStr = plugin.getConfigManager().getConfigSection("storage.mode", entity, permissionList).getString("storage.mode");

        plugin.getSchedulerManager().execute(baseLocation, () -> {
            try {
                grave.setInventory(createGraveInventory(
                        grave,
                        baseLocation,
                        itemStackList,
                        parsedTitle,
                        getStorageMode(storageModeStr)
                ));
            } catch (Throwable t) {
                plugin.getLogger().warning("Failed to create grave inventory for " + grave.getUUID() + ": " + t.getMessage());
                plugin.logStackTrace(t);
            }
        });

        plugin.debugMessage("Creating grave " + grave.getUUID() + " for entity " + entityName, 1);
        return grave;
    }

    /**
     * Restores graves that are in cache but missing from the world.
     */
    private void restoreMissingGraves() {
        Map<UUID, Grave> graveMap = plugin.getCacheManager().getGraveMap();
        if (graveMap == null || graveMap.isEmpty()) return;

        for (Grave grave : graveMap.values()) {
            if (grave == null) continue;

            UUID id = grave.getUUID();
            if (knownGraves.contains(id)) continue;

            Location loc;
            try {
                loc = grave.getLocationDeath();
            } catch (Throwable t) {
                plugin.debugMessage("Failed to get location for grave " + id + ": " + t.getMessage(), 2);
                continue;
            }

            if (loc == null || loc.getWorld() == null) {
                plugin.debugMessage("Cannot restore grave " + id + ": invalid location.", 2);
                continue;
            }

            boolean placed;
            try {
                placed = isGravePlaced(grave);
            } catch (Throwable t) {
                plugin.debugMessage("isGravePlaced threw for grave " + id + ": " + t.getMessage(), 2);
                placed = false;
            }

            if (!placed) {
                plugin.debugMessage("Grave " + id + " missing from world. Scheduling placement.", 1);

                Location scheduleAnchor = loc;
                Grave scheduleGrave = grave;

                plugin.getSchedulerManager().execute(scheduleAnchor, () -> {
                    try {
                        if (isGravePlaced(scheduleGrave)) return; // double-check inside scheduler
                        plugin.getGraveManager().placeGrave(scheduleAnchor, scheduleGrave);
                        knownGraves.add(id); // mark as successfully placed
                    } catch (Throwable t) {
                        plugin.getLogger().warning("Failed to place grave " + id + ": " + t.getMessage());
                        plugin.logStackTrace(t);
                    }
                });
            } else {
                knownGraves.add(id);
            }
        }
    }

    /**
     * Determines if the grave is placed in the world by checking for any physical
     * block or entity presence at the grave's location. This includes checking for
     * plugin-provided furniture/blocks and NPC corpses.
     *
     * @param grave the grave to check.
     * @return true if a block or entity is present at the grave's location (including integrations).
     */
    public boolean isGravePlaced(Grave grave) {
        if (grave == null) return false;
        UUID id = grave.getUUID();
        if (knownGraves.contains(id)) return true;

        Location location = grave.getLocationDeath();
        if (location == null || location.getWorld() == null) return false;

        try {
            String pid = null;
            try { pid = grave.getProviderId(); } catch (Throwable ignored) {}

            if (pid != null && !pid.isBlank()) {
                GraveProvider p = RegisterGraveProviders.getById(pid);
                if (p != null) {
                    try {
                        if (p.isPlaced(grave)) {
                            knownGraves.add(id);
                            return true;
                        }
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}

        try {
            IntegrationManager im = plugin.getIntegrationManager();
            if (im.hasFurnitureLib() && im.getFurnitureLib().hasFurniture(grave)) {
                knownGraves.add(id); return true;
            }
            if (im.hasFurnitureEngine() && im.getFurnitureEngine().hasFurniture(grave)) {
                knownGraves.add(id); return true;
            }
            if (im.hasFancyNpcs() && im.getFancyNpcs().hasCorpse(grave)) {
                knownGraves.add(id); return true;
            }
            if (im.hasItemsAdder() && (im.getItemsAdder().hasBlock(grave) || im.getItemsAdder().hasFurniture(grave))) {
                knownGraves.add(id); return true;
            }
            if (im.hasOraxen() && (im.getOraxen().hasBlock(grave) || im.getOraxen().hasFurniture(grave))) {
                knownGraves.add(id); return true;
            }
            if (im.hasNexo() && (im.getNexo().hasBlock(grave) || im.getNexo().hasFurniture(grave))) {
                knownGraves.add(id); return true;
            }
            if (im.hasCraftEngine() &&
                    (im.getCraftEngine().hasBlock(grave) || im.getCraftEngine().hasFurniture(grave))) {
                knownGraves.add(id);
                return true;
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("Integration check failed in isGravePlaced: " + t.getMessage());
        }

        CompletableFuture<Boolean> result = new CompletableFuture<>();
        plugin.getSchedulerManager().execute(location, () -> {
            try {
                Collection<Entity> nearby = location.getWorld().getNearbyEntities(location, 0.49, 0.49, 0.49);
                if (!nearby.isEmpty()) {
                    result.complete(true);
                    return;
                }

                Block block = location.getBlock();
                if (isHeadBlock(block)) {
                    plugin.getBlockManager().createBlock(location, grave);
                }

                result.complete(false);
            } catch (Throwable t) {
                plugin.debugMessage("isGravePlaced region work failed for " + id + " → treating as placed. Reason: " + t, 2);
                result.complete(true);
            }
        });

        try {
            boolean placed = result.get(100, TimeUnit.MILLISECONDS);
            if (placed) knownGraves.add(id);
            return placed;
        } catch (Exception e) {
            plugin.debugMessage("isGravePlaced timed out or failed for " + id + " → assuming placed.", 2);
            return true;
        }
    }

    private boolean isHeadBlock(Block block) {
        String n = block.getType().name();
        return "PLAYER_HEAD".equals(n)
                || "PLAYER_WALL_HEAD".equals(n)
                || "SKULL".equals(n)
                || "LEGACY_SKULL".equals(n);
    }

    /**
     * Retrieves the storage mode for a given string representation.
     *
     * @param string the string representation of the storage mode.
     * @return the corresponding storage mode.
     */
    public Grave.StorageMode getStorageMode(String string) {
        if (string == null || string.isEmpty()) {
            return Grave.StorageMode.EXACT;
        }

        try {
            Grave.StorageMode storageMode = Grave.StorageMode.valueOf(string.toUpperCase(java.util.Locale.ROOT));

            if (storageMode == Grave.StorageMode.CHESTSORT
                    && !plugin.getIntegrationManager().hasChestSort()) {
                return Grave.StorageMode.COMPACT;
            }

            return storageMode;
        } catch (IllegalArgumentException ignored) {
            return Grave.StorageMode.EXACT;
        }
    }

    /**
     * Places a grave at a specified location.
     *
     * @param location the location to place the grave.
     * @param grave    the grave to be placed.
     */
    public void placeGrave(Location location, Grave grave) {
        if (location == null || location.getWorld() == null || grave == null) return;

        Location anchor = location.clone();

        plugin.getSchedulerManager().execute(anchor, () -> {
            try {
                List<GraveProvider> providers = new ArrayList<>(RegisterGraveProviders.getAll());
                if (!providers.isEmpty()) {
                    providers.sort(Comparator.comparingInt(GraveProvider::order));

                    String preferredId = null;
                    try {
                        preferredId = grave.getProviderId();
                    } catch (Throwable ignored) {}

                    if (preferredId != null && !preferredId.isBlank()) {
                        GraveProvider preferred = RegisterGraveProviders.getById(preferredId);
                        if (preferred != null) {
                            if (tryPlaceWithProvider(anchor, grave, preferred)) {
                                return;
                            }
                        }
                    }

                    for (GraveProvider p : providers) {
                        if (p == null) continue;

                        if (preferredId != null && preferredId.equalsIgnoreCase(p.id())) {
                            continue;
                        }

                        if (tryPlaceWithProvider(anchor, grave, p)) {
                            return;
                        }
                    }
                }

                grave.setProviderId(null);
                plugin.getDataManager().updateGrave(grave, "provider_id", null);

                createGraveIntegrations(anchor, grave);

            } catch (Throwable t) {
                plugin.getLogger().warning("Failed to place grave " + grave.getUUID() + ": " + t.getMessage());
                plugin.logStackTrace(t);
            }
        });
    }

    /**
     * Attempts to place a grave using a single provider, including post-success default head/hologram behavior.
     *
     * @return true if placed successfully by this provider; false otherwise
     */
    private boolean tryPlaceWithProvider(Location anchor, Grave grave, GraveProvider p) {
        boolean hologramCreated = false;
        boolean headPlaced = false;
        Material headMat = null;

        try {
            if (p.shouldUseGraveHead()) {
                String matName = plugin.getConfigManager().getConfigSection("block.material", grave).getString("block.material", "PLAYER_HEAD");

                try { headMat = Material.valueOf(matName); } catch (Throwable ignored) {}
                if (headMat == null) { try { headMat = Material.valueOf("PLAYER_HEAD"); } catch (Throwable ignored) {} }

                createGraveBlock(anchor, grave, p.shouldBlockBeReplaceable());
                headPlaced = headMat != null;
                plugin.getHologramManager().createHologram(anchor, grave);
                hologramCreated = true;
            } else {
                plugin.getHologramManager().createHologram(anchor, grave);
                hologramCreated = true;
            }

            p.place(anchor, grave);

            boolean placed;
            try {
                placed = p.isPlaced(grave);
            } catch (Throwable t) {
                placed = false;
                GravesXGraveProviderException wrapped = GravesXGraveProviderException.forProvider(p, anchor, grave, "isPlaced() threw after place()", t);
                plugin.getLogger().log(Level.WARNING, wrapped.getMessage(), wrapped);
            }

            if (!placed) {
                plugin.debugMessage("[CustomGraveProvider " + p.id() + " (order=" + p.order() + ")] place() returned without error, but isPlaced=false at " + anchor + ". Assuming success. Provider should implement a reliable isPlaced().", 2);
            } else {
                plugin.debugMessage("[CustomGraveProvider " + p.id() + " (order=" + p.order() + ")] placed successfully.", 1);
            }

            grave.setProviderId(p.id());
            plugin.getDataManager().updateGrave(grave, "provider_id", p.id());

            return true;

        } catch (Throwable t) {
            GravesXGraveProviderException wrapped = (t instanceof GravesXGraveProviderException) ? (GravesXGraveProviderException) t : GravesXGraveProviderException.forProvider(p, anchor, grave, t);

            plugin.getLogger().severe("Failed to place grave from GraveProvider " + p.id() + " (order=" + p.order() + "): " + wrapped.getMessage());
            plugin.logStackTrace(wrapped);

            try {
                if (hologramCreated) plugin.getHologramManager().removeHologram(grave);
            } catch (Throwable ignored) {}

            try {
                if (headPlaced && anchor.getBlock().getType() == headMat) {
                    anchor.getBlock().setType(Material.AIR);
                }
            } catch (Throwable ignored) {}

            try {
                plugin.getBlockManager().removeBlock(grave);
            } catch (Throwable ignored) {}

            return false;
        }
    }

    /**
     * Public helper to create or replace the grave block at the given location.
     *
     * @param location the location to place the block at
     * @param grave  the associated grave
     */
    public void createGraveBlock(@NotNull Location location, @NotNull Grave grave) {
        createGraveBlock(location, grave, false);
    }

    /**
     * Public helper to create or replace the grave block at the given location.
     *
     * @param location             the location to place the block at
     * @param grave                the associated grave
     * @param storeReplacementData whether the original block state should be restored when the grave is removed
     */
    public void createGraveBlock(@NotNull Location location, @NotNull Grave grave, boolean storeReplacementData) {
        try {
            plugin.getBlockManager().createBlock(location, grave, storeReplacementData);
        } catch (Throwable t) {
            String world = location.getWorld() != null ? location.getWorld().getName() : null;
            plugin.getLogger().warning("Failed to create grave block for " + grave.getUUID() + " at " + world + ", " + location.getBlockX() + "x, " + location.getBlockY() + "y, " + location.getBlockZ() + "z: " + t.getMessage());
            plugin.logStackTrace(t);
        }
    }

    /**
     * Invokes integrations that only require a {@link Location} and {@link Grave},
     * not {@link com.ranull.graves.data.BlockData}.
     *
     * @param anchor the anchor location for the grave (already rounded/offset)
     * @param grave  the grave being placed
     */
    private void createGraveIntegrations(@NotNull Location anchor, @NotNull Grave grave) {
        if (plugin.getIntegrationManager().hasFurnitureLib() && plugin.getConfigManager().getConfigSection("furniturelib.enabled", grave).getBoolean("furniturelib.enabled", true)) {
            plugin.debugMessage("Creating FurnitureLib furniture grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave, true);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getFurnitureLib().createFurniture(anchor, grave);
        } else if (plugin.getIntegrationManager().hasFurnitureEngine() && plugin.getConfigManager().getConfigSection("furnitureengine.enabled", grave).getBoolean("furnitureengine.enabled", true)) {
            plugin.debugMessage("Creating FurnitureEngine furniture grave for " + grave.getUUID(), 1);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getFurnitureEngine().createFurniture(anchor, grave);
        } else if (plugin.getIntegrationManager().hasItemsAdder() && plugin.getConfigManager().getConfigSection("itemsadder.furniture.enabled", grave).getBoolean("itemsadder.furniture.enabled", true)) {
            plugin.debugMessage("Creating ItemsAdder furniture grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave, true);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getItemsAdder().createFurniture(anchor, grave);
        } else if (plugin.getIntegrationManager().hasItemsAdder() && plugin.getConfigManager().getConfigSection("itemsadder.block.enabled", grave).getBoolean("itemsadder.block.enabled", true)) {
            plugin.debugMessage("Creating ItemsAdder block grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getItemsAdder().createBlock(anchor, grave);
        } else if (plugin.getIntegrationManager().hasOraxen() && plugin.getConfigManager().getConfigSection("oraxen.furniture.enabled", grave).getBoolean("oraxen.furniture.enabled", true)) {
            plugin.debugMessage("Creating Oraxen furniture grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave, true);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getOraxen().createFurniture(anchor, grave);
        } else if (plugin.getIntegrationManager().hasOraxen() && plugin.getConfigManager().getConfigSection("oraxen.block.enabled", grave).getBoolean("oraxen.block.enabled", true)) {
            plugin.debugMessage("Creating Oraxen block grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getOraxen().createBlock(anchor, grave);
        } else if (plugin.getIntegrationManager().hasNexo() && plugin.getConfigManager().getConfigSection("nexo.furniture.enabled", grave).getBoolean("nexo.furniture.enabled", true)) {
            plugin.debugMessage("Creating Nexo furniture grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave, true);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getNexo().createFurniture(anchor, grave);
        } else if (plugin.getIntegrationManager().hasNexo() && plugin.getConfigManager().getConfigSection("nexo.block.enabled", grave).getBoolean("nexo.block.enabled", true)) {
            plugin.debugMessage("Creating Nexo block grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getNexo().createBlock(anchor, grave);
        } else if (plugin.getIntegrationManager().hasCraftEngine() && plugin.getConfigManager().getConfigSection("craftengine.furniture.enabled", grave).getBoolean("craftengine.furniture.enabled", true)) {
            plugin.debugMessage("Creating CraftEngine furniture grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave, true);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getCraftEngine().createFurniture(anchor, grave);
        } else if (plugin.getIntegrationManager().hasCraftEngine() && plugin.getConfigManager().getConfigSection("craftengine.block.enabled", grave).getBoolean("craftengine.block.enabled", true)) {
            plugin.debugMessage("Creating CraftEngine block grave for " + grave.getUUID(), 1);
            createGraveBlock(anchor, grave);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getCraftEngine().createBlock(anchor, grave);
        } else if (plugin.getIntegrationManager().hasPlayerNPC() && plugin.getConfigManager().getConfigSection("playernpc.corpse.enabled", grave).getBoolean("playernpc.corpse.enabled", true)) {
            plugin.debugMessage("Creating PlayerNPC corpse grave for " + grave.getUUID(), 1);
            plugin.getHologramManager().createHologram(anchor, grave);
            plugin.getIntegrationManager().getPlayerNPC().createCorpse(anchor, grave);
        } else if (plugin.getIntegrationManager().hasMannequins() && plugin.getConfigManager().getConfigSection("mannequins.corpse.enabled", grave).getBoolean("mannequins.corpse.enabled", true)) {
            plugin.debugMessage("Creating Mannequins corpse grave for " + grave.getUUID(), 1);
            plugin.getIntegrationManager().getMannequins().createCorpse(grave.getUUID(), grave.getLocationDeath(), grave);
            plugin.getHologramManager().createHologram(anchor, grave);
        } else if (plugin.getIntegrationManager().hasFancyNpcs() && plugin.getConfigManager().getConfigSection("fancynpcs.corpse.enabled", grave).getBoolean("fancynpcs.corpse.enabled", true)) {
            if (!plugin.getIntegrationManager().hasFloodgate()) {
                plugin.debugMessage("Creating FancyNPCs corpse grave for " + grave.getUUID() + " (no Floodgate)", 1);
                plugin.getHologramManager().createHologram(anchor, grave);
                plugin.getIntegrationManager().getFancyNpcs().createCorpse(grave.getUUID(), grave.getLocationDeath(), grave);
            } else {
                try {
                    if (plugin.getIntegrationManager().getFloodgate().isFloodgateId(grave.getOwnerUUID())) {
                        plugin.debugMessage("Creating FancyNPCs Bedrock-compatible corpse grave for " + grave.getUUID(), 1);
                        plugin.getHologramManager().createHologram(anchor, grave);
                        plugin.getIntegrationManager().getFancyNpcs().createBedrockcompatCorpse(grave.getUUID(), grave.getLocationDeath(), grave);
                    } else {
                        plugin.debugMessage("Creating FancyNPCs corpse grave for " + grave.getUUID() + " (Java player)", 1);
                        plugin.getHologramManager().createHologram(anchor, grave);
                        plugin.getIntegrationManager().getFancyNpcs().createCorpse(grave.getUUID(), grave.getLocationDeath(), grave);
                    }
                } catch (Throwable ignored) {
                    plugin.debugMessage("FancyNPCs Floodgate check failed; falling back to standard corpse for " + grave.getUUID(), 1);
                    plugin.getHologramManager().createHologram(anchor, grave);
                    plugin.getIntegrationManager().getFancyNpcs().createCorpse(grave.getUUID(), grave.getLocationDeath(), grave);
                }
            }
        } else {
            if (plugin.getConfigManager().getConfigSection("armor-stand.enabled", grave).getBoolean("armor-stand.enabled", false)) {
                plugin.debugMessage("Creating ArmorStand grave for " + grave.getUUID(), 1);
                createGraveBlock(anchor, grave, true);
                plugin.getHologramManager().createHologram(anchor, grave);
                plugin.getEntityManager().createArmorStand(anchor, grave);
            } else if (plugin.getConfigManager().getConfigSection("item-frame.enabled", grave).getBoolean("item-frame.enabled", false)) {
                plugin.debugMessage("Creating ItemFrame grave for " + grave.getUUID(), 1);
                createGraveBlock(anchor, grave, true);
                plugin.getHologramManager().createHologram(anchor, grave);
                plugin.getEntityManager().createItemFrame(anchor, grave);
            } else {
                plugin.debugMessage("Creating Block grave for " + grave.getUUID(), 1);
                createGraveBlock(anchor, grave);
                plugin.getHologramManager().createHologram(anchor, grave);
            }
        }
    }

    /**
     * Opens a grave with a title translated for the viewing player's locale.
     * Also repairs inventories restored from caches without their titles.
     *
     * @param player player opening the grave
     * @param grave grave to open
     */
    private void openLocalizedGraveInventory(Player player, Grave grave) {
        Inventory current = grave.getInventory();

        String rawTitle = plugin.getLanguageManager().get(player, "message.gui.title");
        String parsedTitle = StringUtil.parseString(rawTitle, player, grave.getLocationDeath(), grave, plugin);
        String title = plugin.getIntegrationManager().hasMiniMessage() ? MiniMessage.parseString(parsedTitle) : parsedTitle;

        Inventory localized = plugin.getServer().createInventory(grave, current.getSize(), title);
        localized.setContents(current.getContents());
        grave.setInventory(localized);
        player.openInventory(localized);
    }

    /**
     * Retrieves the grave inventory for a specified grave and living entity.
     *
     * @param grave                 the grave.
     * @param livingEntity          the living entity.
     * @param graveItemStackList    the list of item stacks to be included in the grave.
     * @param removedItemStackList  the list of item stacks to be removed.
     * @param permissionList        the list of permissions associated with the grave.
     * @return the created grave inventory.
     */
    public Inventory getGraveInventory(Grave grave, LivingEntity livingEntity, List<org.bukkit.inventory.ItemStack> graveItemStackList, List<org.bukkit.inventory.ItemStack> removedItemStackList, List<String> permissionList) {

        String title;
        if (plugin.getIntegrationManager().hasMiniMessage()) {
            String newTitle = StringUtil.parseString(plugin.getLanguageManager().get(plugin.getServer().getPlayer(grave.getOwnerUUID()), "message.gui.title"), livingEntity, grave.getLocationDeath(), grave, plugin);
            title = MiniMessage.parseString(newTitle);
        } else {
            title = StringUtil.parseString(plugin.getLanguageManager().get(plugin.getServer().getPlayer(grave.getOwnerUUID()), "message.gui.title"), livingEntity, grave.getLocationDeath(), grave, plugin);
        }

        Grave.StorageMode storageMode = getStorageMode(plugin.getConfigManager().getConfigSection("storage.mode", grave).getString("storage.mode"));

        return plugin.getGraveManager().createGraveInventory(grave, grave.getLocationDeath(), graveItemStackList, title, storageMode);
    }

    /**
     * Creates a grave inventory with the specified parameters.
     *
     * @param inventoryHolder the holder of the inventory.
     * @param location        the location of the grave.
     * @param itemStackList   the list of item stacks to be included in the inventory.
     * @param title           the title of the inventory.
     * @param storageMode     the storage mode for the inventory.
     * @return the created inventory.
     */
    public Inventory createGraveInventory(InventoryHolder inventoryHolder, Location location, List<ItemStack> itemStackList, String title, Grave.StorageMode storageMode) {
        if (storageMode == Grave.StorageMode.COMPACT || storageMode == Grave.StorageMode.CHESTSORT) {

            Inventory tempInventory = plugin.getServer().createInventory(null, 54);
            int counter = 0;

            for (ItemStack itemStack : itemStackList) {
                if (getItemStacksSize(tempInventory.getContents()) < tempInventory.getSize()) {
                    if (itemStack != null && !MaterialUtil.isAir(itemStack.getType())) {
                        tempInventory.addItem(itemStack);
                        counter++;
                    }
                } else if (itemStack != null && location != null && location.getWorld() != null) {
                    location.getWorld().dropItem(location, itemStack);
                }
            }

            counter = 0;
            for (ItemStack itemStack : tempInventory.getContents()) {
                if (itemStack != null) {
                    counter++;
                }
            }

            Inventory inventory = plugin.getServer().createInventory(inventoryHolder, InventoryUtil.getInventorySize(counter), title);

            for (ItemStack itemStack : tempInventory.getContents()) {
                if (itemStack != null && location != null && location.getWorld() != null) {
                    inventory.addItem(itemStack).forEach((key, value) -> location.getWorld().dropItem(location, value));
                }
            }

            if (storageMode == Grave.StorageMode.CHESTSORT
                    && plugin.getIntegrationManager().hasChestSort()) {
                plugin.getIntegrationManager().getChestSort().sortInventory(inventory);
            }

            return inventory;

        } else if (storageMode == Grave.StorageMode.EXACT) {
            // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
            if (plugin.getVersionManager().hasEnchantmentCurse()) {
                itemStackList.removeIf(itemStack -> itemStack != null && itemStack.containsEnchantment(Enchantment.VANISHING_CURSE));
            }

            ItemStack itemStackAir = new ItemStack(org.bukkit.Material.AIR);
            Inventory inventory = plugin.getServer().createInventory(inventoryHolder, InventoryUtil.getInventorySize(itemStackList.size()), title);

            int counter = 0;
            for (ItemStack itemStack : itemStackList) {
                if (counter < inventory.getSize()) {
                    inventory.setItem(counter, itemStack != null ? itemStack : itemStackAir);
                } else if (itemStack != null && location != null && location.getWorld() != null) {
                    location.getWorld().dropItem(location, itemStack);
                }
                counter++;
            }

            return inventory;
        }

        return null;
    }

    /**
     * Gets the size of the item stacks array.
     *
     * @param itemStacks the array of item stacks.
     * @return the number of non-null item stacks in the array.
     */
    public int getItemStacksSize(ItemStack[] itemStacks) {
        if (itemStacks == null) {
            return 0;
        }

        int counter = 0;
        for (ItemStack itemStack : itemStacks) {
            if (itemStack != null) {
                counter++;
            }
        }
        return counter;
    }

    /**
     * Breaks a grave at its death location.
     *
     * @param grave the grave to be broken.
     */
    public void breakGrave(Grave grave) {
        breakGrave(grave.getLocationDeath(), grave);
    }

    /**
     * Breaks a grave at the specified location.
     *
     * @param location the location to break the grave.
     * @param grave    the grave to be broken.
     */
    public void breakGrave(Location location, Grave grave) {
        if (grave == null) {
            return;
        }
        if (location == null || location.getWorld() == null) {
            removeGrave(grave);
            plugin.debugMessage("Grave " + grave.getUUID() + " broken (no valid location/world for drops)", 1);
            return;
        }

        Location anchor = location.clone();
        plugin.getSchedulerManager().execute(anchor, () -> {
            try {
                dropGraveItems(anchor, grave);
                dropGraveExperience(anchor, grave);
                if (grave.getLocationDeath().getBlock().getType() == Material.valueOf(plugin.getConfigManager().getConfigSection("block.material", grave).getString("block.material", "PLAYER_HEAD"))) {
                    grave.getLocationDeath().getBlock().setType(Material.valueOf("AIR"));
                }
                removeGrave(grave);
                plugin.debugMessage("Grave " + grave.getUUID() + " broken", 1);
            } catch (Throwable t) {
                plugin.debugMessage("Grave " + grave.getUUID() + " failed to break due to an error", 2);
                plugin.getLogger().severe("Error while dropping items/XP for grave " + grave.getUUID() + ": " + t.getMessage());
                plugin.logStackTrace(t);
            }
        });
    }

    /**
     * Drops the items from a grave at the specified location.
     * <p>
     * Folia-compatible: item drops are executed on the correct region thread
     * using {@code location} as the anchor.
     * </p>
     *
     * @param location the location to drop the items.
     * @param grave    the grave containing the items.
     */
    public void dropGraveItems(Location location, Grave grave) {
        if (grave == null || location == null || location.getWorld() == null) {
            return;
        }

        Inventory inv = grave.getInventory();

        Location anchor = location.clone();
        plugin.getSchedulerManager().execute(anchor, () -> {
            try {
                World world = anchor.getWorld();
                if (world == null) {
                    return;
                }

                dropInventory(world, anchor, inv);
                plugin.getDataManager().saveGrave(grave);
            } catch (Throwable t) {
                plugin.debugMessage("dropGraveItems failed for " + grave.getUUID() + ": " + t.getMessage(), 2);
                plugin.logStackTrace(t);
            }
        });
    }

    /**
     * Drops every item in an inventory and clears it. Must run on the thread that owns the location.
     */
    private void dropInventory(World world, Location location, Inventory inventory) {
        for (ItemStack itemStack : inventory.getContents()) {
            if (itemStack != null) {
                world.dropItemNaturally(location, itemStack);
            }
        }

        inventory.clear();
    }

    /**
     * Gives the experience from a grave to a player.
     *
     * @param player the player to receive the experience.
     * @param grave  the grave containing the experience.
     */
    public void giveGraveExperience(Player player, Grave grave) {
        if (player == null || grave == null) {
            return;
        }

        int xp = grave.getExperience();
        if (xp <= 0) {
            return;
        }

        plugin.getSchedulerManager().execute(player, () -> {
            if (!player.isOnline()) {
                return;
            }
            player.giveExp(xp);
            grave.setExperience(0);
            plugin.getDataManager().updateGrave(grave, "experience", 0);
            plugin.getEntityManager().playWorldSound("ENTITY_EXPERIENCE_ORB_PICKUP", player);
        });
    }

    /**
     * Drops the experience from a grave at the specified location.
     *
     * @param location the location to drop the experience.
     * @param grave    the grave containing the experience.
     */
    public void dropGraveExperience(Location location, Grave grave) {
        if (grave == null || location == null || location.getWorld() == null) {
            return;
        }

        int xp = grave.getExperience();
        if (xp <= 0) {
            return;
        }

        Location anchor = location.clone();
        plugin.getSchedulerManager().execute(anchor, () -> {
            try {
                World world = anchor.getWorld();
                if (world == null) {
                    throw new GravesXNullPointerException("World returned null for grave " + grave.getUUID());
                }

                ExperienceOrb experienceOrb = (ExperienceOrb) world.spawnEntity(anchor, EntityType.EXPERIENCE_ORB);

                experienceOrb.setExperience(xp);
                plugin.debugMessage("Dropping experience for grave " + grave.getUUID() + " in the amount of " + grave.getExperience(), 1);
                grave.setExperience(0);
                plugin.getDataManager().updateGrave(grave, "experience", 0);
            } catch (Throwable t) {
                plugin.getLogger().severe("Unable to drop grave experience in the total of " + grave.getExperience() + ": " + t.getMessage());
                plugin.logStackTrace(t);
            }
        });
    }

    /**
     * Retrieves a list of graves associated with a player.
     *
     * @param player the player to retrieve the graves for.
     * @return the list of graves.
     */
    public List<Grave> getGraveList(Player player) {
        return getGraveList(player.getUniqueId());
    }

    /**
     * Retrieves a list of graves associated with an offline player.
     *
     * @param player the offline player to retrieve the graves for.
     * @return the list of graves.
     */
    public List<Grave> getGraveList(OfflinePlayer player) {
        return getGraveList(player.getUniqueId());
    }

    /**
     * Retrieves a list of graves associated with an entity.
     *
     * @param entity the entity to retrieve the graves for.
     * @return the list of graves.
     */
    public List<Grave> getGraveList(Entity entity) {
        return getGraveList(entity.getUniqueId());
    }

    /**
     * Retrieves a list of graves associated with a UUID.
     *
     * @param uuid the UUID to retrieve the graves for.
     * @return the list of graves.
     */
    public List<Grave> getGraveList(UUID uuid) {
        List<Grave> graveList = new ArrayList<>();

        if (uuid == null) {
            return graveList;
        }

        plugin.getCacheManager().getGraveMap().forEach((key, value) -> {
            if (value != null
                    && !value.isAbandoned()
                    && value.getOwnerUUID() != null
                    && value.getOwnerUUID().equals(uuid)) {
                graveList.add(value);
            }
        });

        return graveList;
    }

    /**
     * Retrieves the number of graves associated with an entity.
     *
     * @param entity the entity to retrieve the grave count for.
     * @return the number of graves.
     */
    public int getGraveCount(Entity entity) {
        return getGraveList(entity).size();
    }

    /**
     * Opens a grave for a player.
     *
     * @param entity   the entity attempting to open the grave.
     * @param location the location of the grave.
     * @param grave    the grave to be opened.
     * @return true if the grave was opened successfully, false otherwise.
     */
    public boolean openGrave(Entity entity, Location location, Grave grave) {
        openGrave(entity, location, grave, false);
        return false;
    }

    /**
     * Opens a grave for a player.
     *
     * <p>
     * Folia-compatible: world/player interactions (auto-loot, opening inventories,
     * running commands, playing sounds) are executed on the correct region thread
     * using the provided {@code location} as the anchor. The method returns {@code true}
     * once the operation has been scheduled (if permitted), not necessarily after it completes.
     * </p>
     *
     * @param entity   the entity attempting to open the grave.
     * @param location the location of the grave.
     * @param grave    the grave to be opened.
     * @param preview  whether to open the grave in preview mode (when allowed by config).
     * @return true if the open/auto-loot operation was scheduled, false otherwise.
     */
    public boolean openGrave(Entity entity, Location location, Grave grave, boolean preview) {
        if (!(entity instanceof Player player)) {
            return false;
        }

        Location anchor = (location != null ? location : player.getLocation());
        if (anchor.getWorld() == null) {
            return false;
        }

        final UUID graveUUID = grave.getUUID();
        final UUID viewerUUID = player.getUniqueId();
        final UUID ownerUUID = grave.getOwnerUUID();
        final boolean isOwner = ownerUUID != null && ownerUUID.equals(viewerUUID);

        plugin.getSchedulerManager().execute(anchor, () -> plugin.getEntityManager().swingMainHand(player));

        if (plugin.getEntityManager().canOpenGrave(player, grave)) {
            plugin.getSchedulerManager().execute(anchor, () -> {
                cleanupCompasses(player, grave);

                if (plugin.getConfigManager().getConfigSection("drop.auto-loot.enabled", grave).getBoolean("drop.auto-loot.enabled", true)
                        && (player.isSneaking() && plugin.getPermissionManager().hasGrantedPermission("graves.autoloot", player.getPlayer()))) {

                    if (player.getGameMode() == GameMode.SPECTATOR
                            && !plugin.getPermissionManager().hasGrantedPermission("graves.spectator.bypass", player.getPlayer())) return;

                    if (!plugin.getCacheManager().startViewingGrave(graveUUID, viewerUUID)) {
                        if (isOwner) {
                            closeGrave(grave);
                            if (!plugin.getCacheManager().startViewingGrave(graveUUID, viewerUUID)) {
                                plugin.getEntityManager().sendMessage("message.grave-in-use", player, location, grave);
                                plugin.getEntityManager().playWorldSound("sound.protection", location, grave);
                                return;
                            }
                        } else {
                            plugin.getEntityManager().sendMessage("message.grave-in-use", player, location, grave);
                            plugin.getEntityManager().playWorldSound("sound.protection", location, grave);
                            return;
                        }
                    }

                    try {
                        GraveAutoLootEvent modern = new GraveAutoLootEvent(player, location, grave);
                        plugin.getServer().getPluginManager().callEvent(modern);

                        com.ranull.graves.event.GraveAutoLootEvent legacy =
                                new com.ranull.graves.event.GraveAutoLootEvent(player, location, grave);
                        plugin.getServer().getPluginManager().callEvent(legacy);

                        if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
                            autoLootGrave(player, location, grave, false);

                            if (plugin.getIntegrationManager().hasNoteBlockAPI()) {
                                if (plugin.getIntegrationManager().getNoteBlockAPI().isSongPlayingForPlayer(player)) {
                                    plugin.getIntegrationManager().getNoteBlockAPI().stopSongForPlayer(player);
                                }
                                if (plugin.getIntegrationManager().getNoteBlockAPI().isSongPlayingForAllPlayers()) {
                                    plugin.getIntegrationManager().getNoteBlockAPI().stopSongForAllPlayers();
                                }
                            }
                        }
                    } finally {
                        plugin.getCacheManager().stopViewingGrave(graveUUID, viewerUUID);
                    }

                } else if (plugin.getPermissionManager().hasGrantedPermission("graves.open", player.getPlayer())) {

                    if (!preview) {
                        if (!plugin.getCacheManager().startViewingGrave(graveUUID, viewerUUID)) {
                            if (isOwner) {
                                closeGrave(grave);
                                if (!plugin.getCacheManager().startViewingGrave(graveUUID, viewerUUID)) {
                                    plugin.getEntityManager().sendMessage("message.grave-in-use", player, location, grave);
                                    plugin.getEntityManager().playWorldSound("sound.protection", location, grave);
                                    return;
                                }
                            } else {
                                plugin.getEntityManager().sendMessage("message.grave-in-use", player, location, grave);
                                plugin.getEntityManager().playWorldSound("sound.protection", location, grave);
                                return;
                            }
                        }
                    }

                    if (plugin.getConfigManager().getConfigSection("grave.preview", grave).getBoolean("grave.preview", false)) {
                        grave.setGravePreview(preview);
                    } else {
                        grave.setGravePreview(false);
                    }

                    if (!preview) {
                        plugin.getCacheManager().trackViewedGrave(grave);
                    }

                    openLocalizedGraveInventory(player, grave);
                    plugin.getEntityManager().runCommands("event.command.open", player, location, grave);
                    plugin.getEntityManager().playWorldSound("sound.open", location, grave);
                }
            });

            return true;
        } else {
            plugin.getSchedulerManager().execute(anchor, () -> {
                boolean protPreview = plugin.getConfigManager().getConfigSection("protection.preview", grave).getBoolean("protection.preview", false);
                boolean gravePreview = plugin.getConfigManager().getConfigSection("grave.preview", grave).getBoolean("grave.preview", false);

                if (protPreview && gravePreview) {
                    grave.setGravePreview(preview);
                    openLocalizedGraveInventory(player, grave);
                    plugin.getEntityManager().runCommands("event.command.open", player, location, grave);
                    plugin.getEntityManager().playWorldSound("sound.open", location, grave);

                } else if (protPreview) {
                    grave.setGravePreview(false);
                    openLocalizedGraveInventory(player, grave);
                    plugin.getEntityManager().runCommands("event.command.open", player, location, grave);
                    plugin.getEntityManager().playWorldSound("sound.open", location, grave);

                } else {
                    plugin.getEntityManager().sendMessage("message.protection", player, location, grave);
                    plugin.getEntityManager().playWorldSound("sound.protection", location, grave);
                }
            });
        }

        return false;
    }

    /**
     * Cleans up compasses from a player's inventory that are associated with a grave.
     *
     * @param player the player to clean up the compasses for.
     * @param grave  the grave associated with the compasses.
     */
    public void cleanupCompasses(Player player, Grave grave) {
        if (player == null || grave == null) {
            return;
        }

        Map<ItemStack, UUID> compasses = plugin.getEntityManager().getCompassesFromInventory(player);

        if (compasses.isEmpty()) {
            return;
        }

        for (Map.Entry<ItemStack, UUID> entry : compasses.entrySet()) {
            UUID target = entry.getValue();
            if (target != null && target.equals(grave.getUUID())) {
                try {
                    player.getInventory().remove(entry.getKey());
                } catch (java.lang.Throwable ignored) {
                    // Be defensive against platform quirks
                }
            }
        }
    }

    /**
     * Retrieves a list of locations associated with a grave.
     *
     * @param baseLocation the base location.
     * @param grave        the grave to retrieve the locations for.
     * @return the list of locations ordered by proximity in the same world, followed by other worlds.
     */
    public List<Location> getGraveLocationList(Location baseLocation, Grave grave) {
        if (baseLocation == null || grave == null) {
            return new ArrayList<>();
        }

        List<Location> locationList = new ArrayList<>(plugin.getBlockManager().getBlockList(grave));
        Map<Double, Location> locationMap = new HashMap<>();
        List<Location> otherWorldLocationList = new ArrayList<>();

        if (baseLocation.getWorld() != null) {
            if (!locationList.contains(grave.getLocationDeath())) {
                locationList.add(grave.getLocationDeath());
            }

            for (Location location : locationList) {
                if (location != null) {
                    if (location.getWorld() != null && baseLocation.getWorld().equals(location.getWorld())) {
                        locationMap.put(location.distanceSquared(baseLocation), location);
                    } else {
                        otherWorldLocationList.add(location);
                    }
                }
            }

            locationList = new ArrayList<>(new TreeMap<>(locationMap).values());
            locationList.addAll(otherWorldLocationList);
        }

        return locationList;
    }

    /**
     * Retrieves the nearest grave location to a specified location.
     *
     * @param location the base location.
     * @param grave    the grave to retrieve the location for.
     * @return the nearest grave location, or {@code null} if none found.
     */
    public Location getGraveLocation(Location location, Grave grave) {
        if (location == null || grave == null) {
            return null;
        }

        List<Location> locationList = plugin.getGraveManager().getGraveLocationList(location, grave);

        return (!locationList.isEmpty() ? locationList.get(0) : null);
    }

    /**
     * Automatically loots a grave for a player.
     *
     * @param entity   the entity looting the grave.
     * @param location the location of the grave.
     * @param grave    the grave to be looted.
     * @deprecated Use {@link #autoLootGrave(Entity, Location, Grave, boolean)} instead. This method leaves items that
     * do not fit in the grave, the same as passing {@code false}.
     */
    @Deprecated
    public void autoLootGrave(Entity entity, Location location, Grave grave) {
        autoLootGrave(entity, location, grave, false);
    }

    /**
     * Automatically loots a grave for a player, optionally dropping whatever does not fit.
     *
     * @param entity        the entity looting the grave.
     * @param location      the location of the grave.
     * @param grave         the grave to be looted.
     * @param dropLeftovers true to drop items that do not fit in the player's inventory at the location, which
     *                      empties and removes the grave; false to leave them in the grave.
     */
    public void autoLootGrave(Entity entity, Location location, Grave grave, boolean dropLeftovers) {
        autoLootGrave(entity, location, grave, dropLeftovers, null);
    }

    /**
     * Automatically loots a grave for a player, optionally dropping whatever does not fit.
     *
     * @param entity        the entity looting the grave.
     * @param location      the location of the grave.
     * @param grave         the grave to be looted.
     * @param dropLeftovers true to drop items that do not fit in the player's inventory at the location, which
     *                      empties and removes the grave; false to leave them in the grave.
     * @param onLooted      run once the grave is empty and has been removed, or null. Not run while items remain.
     */
    public void autoLootGrave(Entity entity, Location location, Grave grave, boolean dropLeftovers, @Nullable Runnable onLooted) {
        if (!(entity instanceof Player player)) {
            return;
        }

        Location anchor = (location != null ? location : player.getLocation());
        if (anchor.getWorld() == null) {
            return;
        }

        plugin.getSchedulerManager().execute(anchor, () -> {
            Grave.StorageMode storageMode = getStorageMode(
                    plugin.getConfigManager().getConfigSection("storage.mode", grave).getString("storage.mode")
            );

            if (storageMode == Grave.StorageMode.EXACT) {
                java.util.List<ItemStack> itemStackListLeftOver = new ArrayList<>();
                int counter = 0;
                int inventorySize = player.getInventory().getSize();

                for (ItemStack itemStack : grave.getInventory().getContents()) {
                    if (itemStack != null) {
                        if (player.getInventory().getItem(counter) == null) {
                            if (counter < inventorySize) {
                                player.getInventory().setItem(counter, itemStack);
                                grave.getInventory().remove(itemStack);

                                // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
                                if (counter == 17 && plugin.getVersionManager().hasSecondHand()) {
                                    player.getInventory().setItem(17, itemStack);
                                    grave.getInventory().remove(itemStack);
                                }
                                if ((counter == 39 && InventoryUtil.isHelmet(itemStack))
                                        || (counter == 38 && InventoryUtil.isChestplate(itemStack))
                                        || (counter == 37 && InventoryUtil.isLeggings(itemStack))
                                        || (counter == 36 && InventoryUtil.isBoots(itemStack))) {
                                    InventoryUtil.playArmorEquipSound(player, itemStack);
                                }
                            } else {
                                itemStackListLeftOver.add(itemStack);
                            }
                        } else {
                            itemStackListLeftOver.add(itemStack);
                        }
                    }
                    counter++;
                }

                grave.getInventory().clear();

                for (ItemStack itemStack : itemStackListLeftOver) {
                    for (Map.Entry<Integer, ItemStack> itemStackEntry : player.getInventory().addItem(itemStack).entrySet()) {
                        grave.getInventory().addItem(itemStackEntry.getValue()).forEach((key, value) -> player.getWorld().dropItem(player.getLocation(), value));
                    }
                }
            } else {
                InventoryUtil.equipArmor(grave.getInventory(), player);InventoryUtil.equipItems(grave.getInventory(), player);
            }

            if (plugin.getIntegrationManager().hasBagOfGold()) {
                syncBagOfGoldBalanceAfterAutoloot(player);
            }

            player.updateInventory();

            if (dropLeftovers) {
                dropInventory(anchor.getWorld(), anchor, grave.getInventory());
            }

            plugin.getDataManager().updateGrave(grave, "inventory", InventoryUtil.inventoryToString(grave.getInventory(), plugin));

            plugin.getEntityManager().runCommands("event.command.open", player, location, grave);

            if (grave.getItemAmount() <= 0) {
                if (!tryClaimLoot(grave)) {
                    return;
                }

                plugin.getEntityManager().runCommands("event.command.loot", player, location, grave);
                plugin.getEntityManager().sendMessage("message.looted", player, location, grave);
                plugin.getEntityManager().playWorldSound("sound.close", location, grave);
                plugin.getEntityManager().spawnZombie(location, player, player, grave);

                giveGraveExperience(player, grave);
                playEffect("effect.loot", location, grave);

                removeGrave(grave);
                closeGrave(grave);

                if (onLooted != null) {
                    onLooted.run();
                }

                plugin.debugMessage("Grave " + grave.getUUID() + " autolooted by " + player.getName(), 1);
            } else {
                plugin.getEntityManager().playWorldSound("sound.open", location, grave);
            }
        });
    }

    /**
     * Keeps BagOfGold balance consistent after GravesX programmatically moves items from a grave
     * to the player's inventory (auto-loot path). Inventory API moves do not always fire the same
     * click/pickup handlers BagOfGold uses for balance sync, so we trigger BagOfGold's own
     * reconciliation method once after auto-loot.
     */
    private void syncBagOfGoldBalanceAfterAutoloot(@NotNull Player player) {
        Plugin bagOfGold = plugin.getServer().getPluginManager().getPlugin("BagOfGold");
        if (bagOfGold == null || !bagOfGold.isEnabled()) return;

        try {
            Method getInstance = bagOfGold.getClass().getMethod("getInstance");
            Object instance = getInstance.invoke(null);
            if (instance == null) return;

            Method getRewardManager = instance.getClass().getMethod("getRewardManager");
            Object rewardManager = getRewardManager.invoke(instance);
            if (rewardManager == null) return;

            Method adjustToInventory = rewardManager.getClass()
                    .getMethod("adjustPlayerBalanceToAmounOfMoneyInInventory", Player.class);
            adjustToInventory.invoke(rewardManager, player);
        } catch (Throwable throwable) {
            plugin.debugMessage("Failed to sync BagOfGold balance after grave auto-loot: " + throwable.getMessage(), 1);
        }
    }

    /**
     * Checks if the given location is within configured blocks of any grave.
     *
     * @param location The location to check.
     * @return True if the location is within configured blocks of any grave, false otherwise.
     */
    public boolean isNearGrave(Location location) {
        return isNearGrave(location, null, null);
    }

    /**
     * Overload for player-specific checks.
     */
    public boolean isNearGrave(Location location, Player player) {
        return isNearGrave(location, player, null);
    }

    /**
     * Overload for block-specific checks.
     */
    public boolean isNearGrave(Location location, Block block) {
        return isNearGrave(location, null, block);
    }


    /**
     * Checks if the given location is at the same block position as any grave.
     *
     * @param location The location to check.
     * @param player   Optional player to consider for additional logic.
     * @param block    Optional block to consider for additional logic.
     * @return true if the location matches the block position of any grave; false otherwise.
     */
    public boolean isNearGrave(Location location, Player player, Block block) {
        if (location == null || location.getWorld() == null) {
            return false;
        }

        try {
            Iterable<Grave> graves = plugin.getCacheManager().graves();

            for (Grave grave : graves) {
                if (grave == null) {
                    continue;
                }

                Location base =
                        (player != null) ? player.getLocation()
                                : (block != null) ? block.getLocation()
                                : location;

                Location graveLocation = plugin.getGraveManager().getGraveLocation(base, grave);

                if (graveLocation == null
                        || graveLocation.getWorld() == null
                        || !graveLocation.getWorld().equals(location.getWorld())) {
                    continue;
                }

                if (graveLocation.getBlockX() == location.getBlockX()
                        && graveLocation.getBlockY() == location.getBlockY()
                        && graveLocation.getBlockZ() == location.getBlockZ()) {
                    return true;
                }
            }
        } catch (Throwable ignored) {
            // Graceful fallback in case of any error
        }

        return false;
    }

    /**
     * @deprecated Use {@link #getDamageReason(Grave)} instead for improved accuracy,
     * as it retrieves the stored death cause directly from the grave snapshot rather
     * than relying on a separately provided {@link EntityDamageEvent.DamageCause}.
     * This ensures the returned death reason matches the actual recorded death data.
     *
     * Retrieves the damage reason for a specified damage cause and grave.
     *
     * @param damageCause the cause of the damage.
     * @param grave       the grave associated with the damage.
     * @return the damage reason.
     */
    @Deprecated(since = "2026.4.9.1")
    public String getDamageReason(EntityDamageEvent.DamageCause damageCause, Grave grave) {
        UUID ownerUUID = grave.getOwnerUUID();
        Player owner = ownerUUID != null ? plugin.getServer().getPlayer(ownerUUID) : null;

        List<String> reasons = plugin.getLanguageManager().getList(owner, "message.death-reason");
        String causeName = damageCause.name();

        for (String reason : reasons) {
            if (reason.startsWith(causeName + ":")) {
                return reason.split(":", 2)[1].trim();
            }
        }

        return StringUtil.format(causeName);
    }

    /**
     * Retrieves the damage reason for a specified grave.
     *
     * @param grave       the grave associated with the damage.
     * @return the damage reason.
     */
    public String getDamageReason(Grave grave) {
        UUID ownerUUID = grave.getOwnerUUID();
        Player owner = ownerUUID != null ? Bukkit.getPlayer(ownerUUID) : null;

        List<String> reasons = plugin.getLanguageManager().getList(owner, "message.death-reason");
        String causeName = grave.getDeathCause();

        for (String reason : reasons) {
            if (reason.startsWith(causeName + ":")) {
                return reason.split(":", 2)[1].trim();
            }
        }

        return StringUtil.format(causeName);
    }

    /**
     * Plays an effect at a specified location.
     *
     * @param string   the effect string.
     * @param location the location to play the effect.
     */
    public void playEffect(String string, Location location) {
        playEffect(string, location, null);
    }

    /**
     * Plays an effect at a specified location for a grave.
     *
     * @param string   the effect string.
     * @param location the location to play the effect.
     * @param grave    the grave associated with the effect.
     */
    public void playEffect(String string, Location location, Grave grave) {
        playEffect(string, location, 0, grave);
    }

    /**
     * Plays an effect at a specified location with additional data for a grave.
     * <p>
     * Folia-compatible: effect playback is scheduled on the correct region thread
     * using {@code location} as the anchor.
     * </p>
     *
     * @param string   the effect string (config key or enum name).
     * @param location the location to play the effect.
     * @param data     additional data for the effect.
     * @param grave    the grave associated with the effect.
     */
    public void playEffect(String string, Location location, int data, Grave grave) {
        if (location == null || location.getWorld() == null) {
            return;
        }

        String effectName = string;
        if (grave != null) {
            effectName = plugin.getConfigManager().getConfigSection(string, grave).getString(string);
        }

        if (effectName == null || effectName.isEmpty()) {
            return;
        }

        String resolved = effectName;
        plugin.getSchedulerManager().execute(location, () -> {
            World world = location.getWorld();
            if (world == null) {
                return;
            }
            try {
                Effect effect = Effect.valueOf(resolved.toUpperCase(Locale.ROOT));
                world.playEffect(location, effect, data);
            } catch (IllegalArgumentException ex) {
                plugin.debugMessage(resolved.toUpperCase(Locale.ROOT) + " is not an Effect ENUM", 1);
            }
        });
    }

    /**
     * Checks if an item stack should be ignored based on the entity and permissions.
     *
     * @param itemStack      the item stack to check.
     * @param entity         the entity.
     * @param permissionList the list of permissions.
     * @return true if the item stack should be ignored, false otherwise.
     */
    public boolean shouldIgnoreItemStack(ItemStack itemStack, Entity entity, List<String> permissionList) {
        if (itemStack == null || itemStack.getType() == Material.AIR) {
            return true;
        }

        if (Bukkit.getPluginManager().isPluginEnabled("AdvancedEnchantments")) {
            if (ReflectSupportAE.isSoulbound(itemStack)) {
                entity.getWorld().dropItem(entity.getLocation(), itemStack);
                return true;
            }
            if (ReflectSupportAE.hasWhitScroll(itemStack)) {
                return true;
            }
        }

        if (plugin.getConfigManager().getConfigSection("ignore.item.material", entity, permissionList).getStringList("ignore.item.material").contains(itemStack.getType().name())) {
            return true;
        }

        if (itemStack.hasItemMeta()) {
            ItemMeta itemMeta = itemStack.getItemMeta();

            if (itemMeta != null) {
                if (itemMeta.hasDisplayName()) {
                    for (String s : plugin.getConfigManager().getConfigSection("ignore.item.name", entity, permissionList).getStringList("ignore.item.name")) {
                        if (!s.isEmpty()
                                && itemMeta.getDisplayName().equals(StringUtil.parseString(s, plugin))) {
                            return true;
                        }
                    }

                    for (String s : plugin.getConfigManager().getConfigSection("ignore.item.name-contains", entity, permissionList).getStringList("ignore.item.name-contains")) {
                        if (!s.isEmpty()
                                && itemMeta.getDisplayName().contains(StringUtil.parseString(s, plugin))) {
                            return true;
                        }
                    }
                }

                if (itemMeta.hasLore() && itemMeta.getLore() != null) {
                    List<String> loreLines = itemMeta.getLore();

                    for (String s : plugin.getConfigManager().getConfigSection("ignore.item.lore", entity, permissionList).getStringList("ignore.item.lore")) {
                        if (!s.isEmpty()) {
                            String target = StringUtil.parseString(s, plugin);
                            for (String lore : loreLines) {
                                if (lore.equals(target)) {
                                    return true;
                                }
                            }
                        }
                    }

                    for (String s : plugin.getConfigManager().getConfigSection("ignore.item.lore-contains", entity, permissionList).getStringList("ignore.item.lore-contains")) {
                        if (s.isEmpty()) continue;

                        String parsed = StringUtil.parseString(s, plugin);
                        String[] parts = parsed.split("\\n", -1);

                        if (parts.length == 1) {
                            String needle = parts[0];
                            for (String lore : loreLines) {
                                if (lore != null && !needle.isEmpty() && lore.contains(needle)) {
                                    return true;
                                }
                            }
                        } else {
                            int window = parts.length;
                            for (int start = 0; start <= loreLines.size() - window; start++) {
                                boolean allMatch = true;
                                for (int i = 0; i < window; i++) {
                                    String part = parts[i];
                                    String lore = loreLines.get(start + i);
                                    if (lore == null || (part != null && !part.isEmpty() && !lore.contains(part))) {
                                        allMatch = false;
                                        break;
                                    }
                                }
                                if (allMatch) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        }

        List<String> enchantList = plugin.getConfigManager().getConfigSection("ignore.item.enchantment", entity, permissionList).getStringList("ignore.item.enchantment");

        List<String> enchantContainsList = plugin.getConfigManager().getConfigSection("ignore.item.enchantment-contains", entity, permissionList).getStringList("ignore.item.enchantment-contains");

        for (Map.Entry<Enchantment, Integer> entry : itemStack.getEnchantments().entrySet()) {
            Enchantment enchantment = entry.getKey();
            int level = entry.getValue();

            String fullKey = enchantment.getKey().toString().toLowerCase(Locale.ROOT);
            String shortKey = enchantment.getKey().getKey().toLowerCase(Locale.ROOT);

            for (String configKeyRaw : enchantList) {
                String configKey = StringUtil.parseString(configKeyRaw, plugin).toLowerCase(Locale.ROOT);

                if (configKey.contains("@")) {
                    String[] parts = configKey.split("@");
                    if (parts.length == 2) {
                        String key = parts[0];
                        String lvl = parts[1];
                        if ((key.equals(fullKey) || key.equals(shortKey)) && String.valueOf(level).equals(lvl)) {
                            return true;
                        }
                    }
                }
            }

            for (String containsKeyRaw : enchantContainsList) {
                String containsKey = StringUtil.parseString(containsKeyRaw, plugin).toLowerCase(Locale.ROOT);
                if (!containsKey.isEmpty() && (fullKey.contains(containsKey) || shortKey.contains(containsKey))) {
                    return true;
                }
            }
        }

        List<String> nsKeys = plugin.getConfigManager().getConfigSection("ignore.item.namespacedkeys", entity, permissionList).getStringList("ignore.item.namespacedkeys");
        if (namespacedKeys(itemStack, nsKeys)) {
            return true;
        }

        List<String> nsKeysContains = plugin.getConfigManager().getConfigSection("ignore.item.namespacedkeys-contains", entity, permissionList).getStringList("ignore.item.namespacedkeys-contains");
        if (namespacedKeysContains(itemStack, nsKeysContains)) {
            return true;
        }

        List<String> craftEngineKeys = plugin.getConfigManager().getConfigSection("ignore.item.craftengine", entity, permissionList).getStringList("ignore.item.craftengine");
        if (craftEngineItemId(itemStack, craftEngineKeys, false)) {
            return true;
        }

        List<String> craftEngineKeysContains = plugin.getConfigManager().getConfigSection("ignore.item.craftengine-contains", entity, permissionList).getStringList("ignore.item.craftengine-contains");
        if (craftEngineItemId(itemStack, craftEngineKeysContains, true)) {
            return true;
        }

        return false;
    }
    /**
     * Gets a list of all graves.
     *
     * @return a snapshot list of all graves currently known to the cache (never {@code null}).
     */
    public List<Grave> getAllGraves() {
        Map<UUID, Grave> graveMap = plugin.getCacheManager().getGraveMap();
        if (graveMap == null || graveMap.isEmpty()) {
            return Collections.emptyList();
        }

        List<Grave> snapshot = new ArrayList<>(graveMap.values());

        snapshot.removeIf(Objects::isNull);
        return snapshot;
    }

    /**
     * Checks if a block should be ignored based on the entity and permissions.
     *
     * @param grave           checks to see if the following grave is abandoned.
     * @return true if grave is abandoned, false otherwise.
     */
    public boolean isGraveAbandoned(Grave grave) {
        return grave.isAbandoned();
    }

    /**
     * Exact match against any namespaced key on the item.
     * Accepts "namespace:key" or just "key".
     */
    private boolean namespacedKeys(ItemStack itemStack, List<String> keysToMatch) {
        if (itemStack == null || keysToMatch == null || keysToMatch.isEmpty()) {
            return false;
        }

        Set<String> haystack = extractNamespacedKeys(itemStack);
        if (haystack.isEmpty()) {
            return false;
        }

        for (String raw : keysToMatch) {
            String k = StringUtil.parseString(raw, plugin);
            if (k == null) {
                continue;
            }
            k = k.trim();
            if (k.isEmpty()) {
                continue;
            }
            k = k.toLowerCase(Locale.ROOT);
            if (haystack.contains(k)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Substring match against any namespaced key on the item.
     * Accepts partials like "silk" or "minecraft:".
     */
    private boolean namespacedKeysContains(ItemStack itemStack, List<String> patterns) {
        if (itemStack == null || patterns == null || patterns.isEmpty()) {
            return false;
        }

        Set<String> haystack = extractNamespacedKeys(itemStack);
        if (haystack.isEmpty()) {
            return false;
        }

        for (String raw : patterns) {
            String p = StringUtil.parseString(raw, plugin);
            if (p == null) {
                continue;
            }
            p = p.trim();
            if (p.isEmpty()) {
                continue;
            }
            p = p.toLowerCase(Locale.ROOT);

            for (String key : haystack) {
                if (key.contains(p)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Match CraftEngine custom item ids. Accepts exact ids like "namespace:key" or just "key".
     */
    private boolean craftEngineItemId(ItemStack itemStack, List<String> patterns, boolean contains) {
        if (itemStack == null || patterns == null || patterns.isEmpty()
                || !plugin.getIntegrationManager().hasCraftEngine()) {
            return false;
        }

        String id = plugin.getIntegrationManager().getCraftEngine().getCustomItemId(itemStack);
        if (id == null || id.isBlank()) {
            return false;
        }

        String fullId = id.toLowerCase(Locale.ROOT);
        String shortId = fullId.contains(":") ? fullId.substring(fullId.indexOf(':') + 1) : fullId;
        Set<String> exactHaystack = Set.of(fullId, shortId);

        for (String raw : patterns) {
            String parsed = StringUtil.parseString(raw, plugin);
            if (parsed == null || parsed.isBlank()) {
                continue;
            }

            String needle = parsed.toLowerCase(Locale.ROOT).trim();
            if (contains) {
                if (fullId.contains(needle) || shortId.contains(needle)) {
                    return true;
                }
            } else if (exactHaystack.contains(needle)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Collects namespaced keys present on this item.
     * Includes enchantment keys (applied and stored) and PDC keys.
     * Keys are added in both "namespace:key" and "key" forms, lowercased.
     */
    private Set<String> extractNamespacedKeys(ItemStack itemStack) {
        Set<String> out = new HashSet<>();
        if (itemStack == null) {
            return out;
        }

        // Helper to add both full and short forms
        BiConsumer<NamespacedKey, Set<String>> addKey = (k, set) -> {
            if (k != null) {
                set.add(k.toString().toLowerCase(Locale.ROOT));
                set.add(k.getKey().toLowerCase(Locale.ROOT));
            }
        };

        for (Enchantment ench : itemStack.getEnchantments().keySet()) {
            NamespacedKey k;
            k = ench.getKey();
            if (k.getKey().isEmpty()) continue;
            addKey.accept(k, out);
        }

        ItemMeta meta = itemStack.getItemMeta();

        if (meta instanceof EnchantmentStorageMeta esm) {
            for (Enchantment ench : esm.getStoredEnchants().keySet()) {
                NamespacedKey k;
                k = ench.getKey();
                if (k.getKey().isEmpty()) continue;
                addKey.accept(k, out);
            }
        }

        if (meta != null) {
            try {
                PersistentDataContainer pdc = meta.getPersistentDataContainer();
                for (NamespacedKey k : pdc.getKeys()) {
                    addKey.accept(k, out);
                }
            } catch (NoClassDefFoundError ignored) {
                // PDC not available on this platform/version
            }
        }

        return out;
    }
}
