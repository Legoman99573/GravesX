package com.ranull.graves.manager;

import dev.cwhead.GravesX.manager.SchedulerManager;
import com.ranull.graves.Graves;
import dev.cwhead.GravesX.compatibility.CompatibilityParticleEnum;
import dev.cwhead.GravesX.compatibility.CompatibilitySoundEnum;
import com.ranull.graves.data.EntityData;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.type.Grave;
import com.ranull.graves.util.*;
import dev.cwhead.GravesX.compatibility.CompatibilityTeleport;
import dev.cwhead.GravesX.graveutils.GraveProtectionRole;
import dev.cwhead.GravesX.event.*;
import dev.cwhead.GravesX.util.CustomModelDataUtil;
import org.bukkit.*;
import org.bukkit.block.BlockFace;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.metadata.FixedMetadataValue;
import org.bukkit.metadata.MetadataValue;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;
import java.util.function.Consumer;

/**
 * Manages the operations and lifecycle of entities within the Graves plugin.
 */
public class EntityManager extends EntityDataManager {
    /**
     * The main plugin instance associated with Graves.
     * <p>
     * This {@link Graves} instance represents the core plugin that this Graves is part of. It provides access
     * to the plugin's functionality, configuration, and other services.
     * </p>
     */
    private final Graves plugin;

    private final GraveProtectionRole roles;

    /**
     * Initializes the EntityManager with the specified plugin instance.
     *
     * @param plugin the Graves plugin instance.
     */
    public EntityManager(Graves plugin) {
        super(plugin);
        this.plugin = plugin;
        this.roles = new GraveProtectionRole(plugin);
    }

    /**
     * Swings the main hand of the specified player.
     *
     * @param player the player whose main hand to swing.
     */
    public void swingMainHand(Player player) {
        // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
        if (plugin.getVersionManager().hasSwingHand()) {
            player.swingMainHand();
        } else {
            ReflectionUtil.swingMainHand(player);
        }
    }

    /**
     * Creates a grave compass for the specified player, location, and grave.
     *
     * @param player   the player for whom the compass is created.
     * @param location the location to set on the compass.
     * @param grave    the grave associated with the compass.
     * @return the created compass item stack.
     */
    public ItemStack createGraveCompass(Player player, Location location, Grave grave) {
        GraveCompassAddEvent modern = new GraveCompassAddEvent(player, grave);
        plugin.getServer().getPluginManager().callEvent(modern);

        com.ranull.graves.event.GraveCompassAddEvent legacy =
                new com.ranull.graves.event.GraveCompassAddEvent(player, grave);
        plugin.getServer().getPluginManager().callEvent(legacy);

        if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
            // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
            if (!plugin.getVersionManager().hasPersistentData()) {
                return null;
            }

            Material material = Material.COMPASS;
            if (plugin.getConfigManager().getConfigSection("compass.recovery", grave).getBoolean("compass.recovery")) {
                try {
                    material = Material.valueOf("RECOVERY_COMPASS");
                } catch (IllegalArgumentException ignored) {
                }
            }

            ItemStack itemStack = new ItemStack(material);
            ItemMeta itemMeta = itemStack.getItemMeta();

            if (itemMeta != null) {
                if (plugin.getVersionManager().hasCompassMeta() && itemMeta instanceof CompassMeta compassMeta) {
                    compassMeta.setLodestoneTracked(false);
                    compassMeta.setLodestone(location);
                } else if (itemStack.getType().name().equals("RECOVERY_COMPASS")) {
                    try {
                        player.setLastDeathLocation(location);
                    } catch (NoSuchMethodError ignored) {
                    }
                }

                List<String> loreList = new ArrayList<>();
                int customModelData = plugin.getConfigManager().getConfigSection("compass.model-data", grave).getInt("compass.model-data", -1);

                CustomModelDataUtil.applyCustomModelData(itemMeta, customModelData);

                if (plugin.getConfigManager().getConfigSection("compass.glow", grave).getBoolean("compass.glow")) {
                    Enchantment enchantment = plugin.getVersionManager().getEnchantmentForVersion("DURABILITY");
                    itemMeta.addEnchant(enchantment, 1, true);
                    itemMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                }

                if (plugin.getIntegrationManager().hasMiniMessage()) {
                    String compass_name = StringUtil.parseString("&f" +
                            plugin.getConfigManager().getConfigSection("compass.name", grave).getString("compass.name"), grave, plugin);
                    itemMeta.setDisplayName(MiniMessage.parseString(compass_name));
                    itemMeta.getPersistentDataContainer().set(new NamespacedKey(plugin, "graveUUID"),
                            PersistentDataType.STRING, grave.getUUID().toString());

                    for (String string : plugin.getConfigManager().getConfigSection("compass.lore", grave).getStringList("compass.lore")) {
                        String compass_lore = StringUtil.parseString("&7" + string, location, grave, plugin);
                        loreList.add(MiniMessage.parseString(compass_lore));
                    }
                } else {
                    itemMeta.setDisplayName(ChatColor.WHITE +
                            StringUtil.parseString(plugin.getConfigManager().getConfigSection("compass.name", grave).getString("compass.name"), grave, plugin));
                    itemMeta.getPersistentDataContainer().set(new NamespacedKey(plugin, "graveUUID"),
                            PersistentDataType.STRING, grave.getUUID().toString());

                    for (String string : plugin.getConfigManager().getConfigSection("compass.lore", grave).getStringList("compass.lore")) {
                        loreList.add(ChatColor.GRAY + StringUtil.parseString(string, location, grave, plugin));
                    }
                }

                itemMeta.setLore(loreList);
                itemStack.setItemMeta(itemMeta);
            }

            return itemStack;
        }
        return null;
    }

    /**
     * Retrieves a map of compasses and their associated UUIDs from a player's inventory.
     *
     * @param player the player whose inventory to check.
     * @return a map of compasses and their associated UUIDs.
     */
    public Map<ItemStack, UUID> getCompassesFromInventory(HumanEntity player) {
        Map<ItemStack, UUID> itemStackUUIDMap = new HashMap<>();

        if (plugin.getVersionManager().hasPersistentData()) {
            for (ItemStack itemStack : player.getInventory().getContents()) {
                if (itemStack == null) continue;
                UUID uuid = getGraveUUIDFromItemStack(itemStack);
                if (uuid != null) {
                    itemStackUUIDMap.put(itemStack, uuid);
                }
            }
        }

        return itemStackUUIDMap;
    }

    /**
     * Retrieves the grave UUID from an item stack.
     *
     * @param itemStack the item stack to check.
     * @return the grave UUID, or null if not found.
     */
    public UUID getGraveUUIDFromItemStack(ItemStack itemStack) {
        if (plugin.getVersionManager().hasPersistentData()
                && itemStack != null
                && itemStack.getItemMeta() != null
                && itemStack.getItemMeta().getPersistentDataContainer()
                .has(new NamespacedKey(plugin, "graveUUID"), PersistentDataType.STRING)) {
            return UUIDUtil.getUUID(itemStack.getItemMeta().getPersistentDataContainer()
                    .get(new NamespacedKey(plugin, "graveUUID"), PersistentDataType.STRING));
        }
        return null;
    }

    /**
     * Teleports an entity to a grave-related target location with safety checks, optional delay,
     * movement-to-cancel behavior, and event hooks.
     *
     * @param entity   the entity to teleport (player or other)
     * @param location the base location to use for resolving a safe teleport position
     * @param grave    the grave context (for yaw, messages, permissions, etc.)
     */
    public void teleportEntity(Entity entity, Location location, Grave grave) {
        if (entity == null || location == null || grave == null) {
            return;
        }

        plugin.getSchedulerManager().execute(entity, () -> {
            if (!entity.isValid()) {
                return;
            }

            GravePreTeleportEvent modernPre =
                    new GravePreTeleportEvent(grave, entity);
            plugin.getServer().getPluginManager().callEvent(modernPre);

            com.ranull.graves.event.GravePreTeleportEvent legacy =
                    new com.ranull.graves.event.GravePreTeleportEvent(grave, entity);
            plugin.getServer().getPluginManager().callEvent(legacy);

            if (modernPre.isCancelled() || modernPre.isAddon()
                    || legacy.isCancelled() || legacy.isAddon()) {
                return;
            }

            Location initialLocation = entity.getLocation().clone();
            Location base = LocationUtil.roundLocation(location).clone();

            resolveGraveTeleportLocation(entity, location, grave, resolvedTarget -> {
                if (resolvedTarget == null) {
                    plugin.getEntityManager().sendMessage(
                            "message.teleport-failure",
                            entity,
                            base,
                            grave
                    );
                    return;
                }

                handleResolvedTeleport(
                        entity,
                        base,
                        grave,
                        resolvedTarget,
                        initialLocation
                );
            });
        });
    }

    /**
     * Works out where an entity should land when teleporting to a grave: two blocks in front of the grave's
     * face when that is safe, otherwise the nearest safe spot. Runs on the correct region threads and calls
     * back on the entity's thread with the target, or with {@code null} when no safe spot was found.
     * Fires no events and applies no delay.
     *
     * @param entity   the entity that will teleport
     * @param location the base location (usually the grave or death location)
     * @param grave    the grave context
     * @param callback receives the resolved target, or null
     */
    public void resolveGraveTeleportLocation(Entity entity, Location location, Grave grave, Consumer<Location> callback) {
        if (entity == null || location == null || grave == null) {
            return;
        }

        plugin.getSchedulerManager().execute(entity, () -> {
            if (!entity.isValid()) {
                return;
            }

            Location initialLocation = entity.getLocation().clone();
            Location base = LocationUtil.roundLocation(location).clone();

            BlockFace face = BlockFaceUtil.getYawBlockFace(grave.getYaw());

            boolean faceRelative = plugin.getConfigManager()
                    .getConfigSection("teleport.face-relative", grave)
                    .getBoolean("teleport.face-relative", true);

            float preservedYaw = initialLocation.getYaw();
            float preservedPitch = initialLocation.getPitch();

            plugin.getSchedulerManager().execute(base, () -> {
                Location target = base.clone()
                        .getBlock().getRelative(face).getRelative(face)
                        .getLocation().add(0.5, 0.0, 0.5);

                if (plugin.getLocationManager().isLocationSafePlayer(target)) {
                    if (faceRelative) {
                        target.setYaw(
                                BlockFaceUtil.getBlockFaceYaw(face.getOppositeFace())
                        );
                        target.setPitch(20.0f);
                    } else {
                        target.setYaw(preservedYaw);
                        target.setPitch(preservedPitch);
                    }
                } else {
                    Location safe = plugin.getLocationManager()
                            .getSafeTeleportLocation(
                                    entity,
                                    base.clone().add(0.0, 1.0, 0.0),
                                    grave,
                                    plugin
                            );

                    if (safe != null) {
                        target = safe.add(0.5, 0.0, 0.5);

                        if (faceRelative) {
                            target.setYaw(BlockFaceUtil.getBlockFaceYaw(face));
                            target.setPitch(90.0f);
                        } else {
                            target.setYaw(preservedYaw);
                            target.setPitch(preservedPitch);
                        }
                    } else {
                        target = null;
                    }
                }

                Location resolvedTarget = target == null ? null : target.clone();

                plugin.getSchedulerManager().execute(entity, () -> {
                    if (!entity.isValid()) {
                        return;
                    }

                    callback.accept(resolvedTarget == null || resolvedTarget.getWorld() == null ? null : resolvedTarget);
                });
            });
        });
    }

    private void firePostTeleportAndRollbackIfCancelled(Grave grave, Entity entity, Location from, Location to) {
        GravePostTeleportEvent post = new GravePostTeleportEvent(grave, entity, from, to);
        plugin.getServer().getPluginManager().callEvent(post);

        if (!post.isCancelled()) {
            return;
        }

        if (entity instanceof Player player) {
            CompatibilityTeleport.teleportSafely(player, from, plugin);
        } else if (entity.isValid()) {
            CompatibilityTeleport.teleportSafely(entity, from, plugin);
        }
    }

    /**
     * Plays a world sound at the player's location.
     *
     * @param string the sound identifier.
     * @param player the player whose location to play the sound at.
     */
    public void playWorldSound(String string, Player player) {
        playWorldSound(string, player.getLocation(), null);
    }

    /**
     * Plays a world sound at the player's location, associated with a grave.
     *
     * @param string the sound identifier.
     * @param player the player whose location to play the sound at.
     * @param grave  the grave associated with the sound.
     */
    public void playWorldSound(String string, Player player, Grave grave) {
        playWorldSound(string, player.getLocation(), grave);
    }

    /**
     * Plays a world sound at a specified location, associated with a grave.
     *
     * @param string   the sound identifier.
     * @param location the location to play the sound at.
     * @param grave    the grave associated with the sound.
     */
    public void playWorldSound(String string, Location location, Grave grave) {
        playWorldSound(string, location, grave != null ? grave.getOwnerType() : null, grave != null
                ? grave.getPermissionList() : null, 1, 1);
    }

    /**
     * Plays a world sound at a specified location with additional parameters.
     *
     * @param string         the sound identifier.
     * @param location       the location to play the sound at.
     * @param entityType     the type of entity associated with the sound.
     * @param permissionList the list of permissions associated with the sound.
     * @param volume         the volume of the sound.
     * @param pitch          the pitch of the sound.
     */
    public void playWorldSound(String string, Location location, EntityType entityType, List<String> permissionList,
                               float volume, float pitch) {
        if (location.getWorld() != null) {
            string = plugin.getConfigManager().getConfigSection(string, entityType, permissionList).getString(string);

            if (string != null && !string.isEmpty()) {
                try {
                    Location locCopy = location.clone();
                    String finalString = string;
                    executeRegion(locCopy, () -> {
                        World w = locCopy.getWorld();
                        if (w != null) w.playSound(locCopy, CompatibilitySoundEnum.valueOf(finalString.toUpperCase()), volume, pitch);
                    });
                } catch (IllegalArgumentException exception) {
                    plugin.debugMessage(string.toUpperCase() + " is not a Sound ENUM", 1);
                }
            }
        }
    }

    /**
     * Plays a player-specific sound at the entity's location.
     *
     * @param string the sound identifier.
     * @param entity the entity to play the sound for.
     * @param grave  the grave associated with the sound.
     */
    public void playPlayerSound(String string, Entity entity, Grave grave) {
        playPlayerSound(string, entity, entity.getLocation(), grave.getPermissionList(), 1, 1);
    }

    /**
     * Plays a player-specific sound at a specified location for an entity.
     *
     * @param string   the sound identifier.
     * @param entity   the entity to play the sound for.
     * @param location the location to play the sound at.
     * @param grave    the grave associated with the sound.
     */
    public void playPlayerSound(String string, Entity entity, Location location, Grave grave) {
        playPlayerSound(string, entity, location, grave.getPermissionList(), 1, 1);
    }

    /**
     * Plays a player-specific sound at the entity's location with a permission list.
     *
     * @param string         the sound identifier.
     * @param entity         the entity to play the sound for.
     * @param permissionList the list of permissions associated with the sound.
     */
    public void playPlayerSound(String string, Entity entity, List<String> permissionList) {
        playPlayerSound(string, entity, entity.getLocation(), permissionList, 1, 1);
    }

    /**
     * Plays a player-specific sound at a specified location with a permission list.
     *
     * @param string         the sound identifier.
     * @param entity         the entity to play the sound for.
     * @param location       the location to play the sound at.
     * @param permissionList the list of permissions associated with the sound.
     */
    public void playPlayerSound(String string, Entity entity, Location location, List<String> permissionList) {
        playPlayerSound(string, entity, location, permissionList, 1, 1);
    }

    /**
     * Plays a player-specific sound at a specified location with additional parameters.
     *
     * @param string         the sound identifier.
     * @param entity         the entity to play the sound for.
     * @param location       the location to play the sound at.
     * @param permissionList the list of permissions associated with the sound.
     * @param volume         the volume of the sound.
     * @param pitch          the pitch of the sound.
     */
    public void playPlayerSound(String string, Entity entity, Location location, List<String> permissionList,
                                float volume, float pitch) {
        if (entity instanceof Player player) {
            string = plugin.getConfigManager().getConfigSection(string, entity, permissionList).getString(string);

            if (string != null && !string.isEmpty()) {
                try {
                    Location locCopy = location.clone();
                    String finalString = string;
                    executeRegion(player, () -> player.playSound(locCopy, CompatibilitySoundEnum.valueOf(finalString.toUpperCase()), volume, pitch));
                } catch (IllegalArgumentException exception) {
                    plugin.debugMessage(string.toUpperCase() + " is not a Sound ENUM", 1);
                }
            }
        }
    }

    /**
     * Sends a message to a command sender.
     *
     * @param string        the message identifier.
     * @param commandSender the command sender to send the message to.
     */
    public void sendMessage(String string, CommandSender commandSender) {
        if (commandSender instanceof Player player) {
            sendMessage(string, player, player.getLocation(), null, plugin.getConfigManager().getPermissionList(player));
        }
    }

    /**
     * Sends a message to an entity.
     *
     * @param string the message identifier.
     * @param entity the entity to send the message to.
     */
    public void sendMessage(String string, Entity entity) {
        sendMessage(string, entity, entity.getLocation(), null, plugin.getConfigManager().getPermissionList(entity));
    }

    /**
     * Sends a message to an entity with a permission list.
     *
     * @param string         the message identifier.
     * @param entity         the entity to send the message to.
     * @param permissionList the list of permissions associated with the message.
     */
    public void sendMessage(String string, Entity entity, List<String> permissionList) {
        sendMessage(string, entity, entity.getLocation(), null, permissionList);
    }

    /**
     * Sends a message to an entity at a specified location with a permission list.
     *
     * @param string         the message identifier.
     * @param entity         the entity to send the message to.
     * @param location       the location associated with the message.
     * @param permissionList the list of permissions associated with the message.
     */
    public void sendMessage(String string, Entity entity, Location location, List<String> permissionList) {
        sendMessage(string, entity, location, null, permissionList);
    }

    /**
     * Sends a message to an entity at a specified location associated with a grave.
     *
     * @param string   the message identifier.
     * @param entity   the entity to send the message to.
     * @param location the location associated with the message.
     * @param grave    the grave associated with the message.
     */
    public void sendMessage(String string, Entity entity, Location location, Grave grave) {
        sendMessage(string, entity, location, grave, null);
    }

    /**
     * Sends a message to an entity with a custom name and a permission list.
     *
     * @param string         the message identifier.
     * @param entity         the entity to send the message to.
     * @param name           the custom name associated with the message.
     * @param location       the location associated with the message.
     * @param permissionList the list of permissions associated with the message.
     */
    public void sendMessage(String string, Entity entity, String name, Location location, List<String> permissionList) {
        sendMessage(string, entity, name, location, null, permissionList);
    }

    private void sendMessage(String string, Entity entity, Location location, Grave grave, List<String> permissionList) {
        sendMessage(string, entity, getEntityName(entity), location, grave, permissionList);
    }

    private void sendMessage(String string, Entity entity, String name, Location location, Grave grave, List<String> permissionList) {
        if (entity instanceof Player player) {
            String originalConfigString = string;
            string = plugin.getLanguageManager().get(player, originalConfigString);
            String prefix = plugin.getLanguageManager().get(player, "message.prefix");

            if (string != null && !string.isEmpty()) {
                if (prefix != null && !prefix.isEmpty()) {
                    if (plugin.getIntegrationManager().hasMiniMessage()) {
                        string = prefix + "<white>" + string;
                    } else {
                        string = prefix + string;
                    }
                } else {
                    string = plugin.getIntegrationManager().hasMiniMessage() ? "<white>" + string : "&r" + string;
                }

                String message = StringUtil.parseString(string, entity, name, location, grave, plugin);
                plugin.debugMessage("Message found for " + string + " in language file. Sending message to " + entity.getName() + ".", 2);
                if (plugin.getIntegrationManager().hasMiniMessage()) {
                    MiniMessage.sendMessage(player, message);
                } else {
                    player.sendMessage(message);
                }
            } else {
                plugin.debugMessage("Original string " + originalConfigString + " is empty, no message sent.", 2);
            }
        }
    }

    /**
     * Runs commands associated with an entity, location, and grave.
     *
     * @param string   the command identifier.
     * @param entity   the entity associated with the command.
     * @param location the location associated with the command.
     * @param grave    the grave associated with the command.
     */
    public void runCommands(String string, Entity entity, Location location, Grave grave) {
        runCommands(string, entity, null, location, grave);
    }

    /**
     * Runs commands associated with a name, location, and grave.
     *
     * @param string   the command identifier.
     * @param name     the name associated with the command.
     * @param location the location associated with the command.
     * @param grave    the grave associated with the command.
     */
    public void runCommands(String string, String name, Location location, Grave grave) {
        runCommands(string, null, name, location, grave);
    }

    private void runCommands(String string, Entity entity, String name, Location location, Grave grave) {
        for (String command : plugin.getConfigManager().getConfigSection(string, grave).getStringList(string)) {
            if (command != null && !command.isEmpty()) {
                runConsoleCommand(StringUtil.parseString(command, entity, name, location, grave, plugin));
            }
        }
    }

    private void runConsoleCommand(String string) {
        if (string != null && !string.isEmpty()) {
            ServerCommandEvent serverCommandEvent = new ServerCommandEvent(plugin.getServer().getConsoleSender(), string);

            plugin.getServer().getPluginManager().callEvent(serverCommandEvent);

            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
            if ((plugin.getVersionManager().is_v1_7() || plugin.getVersionManager().is_v1_8())
                    || !serverCommandEvent.isCancelled()) {
                plugin.getSchedulerManager().callSyncMethod(() -> plugin.getServer()
                        .dispatchCommand(serverCommandEvent.getSender(), serverCommandEvent.getCommand()));
                plugin.debugMessage("Running console command " + string, 1);
            }
        }
    }

    /**
     * Runs a function associated with an entity and a specified function name.
     *
     * @param entity   the entity to run the function for.
     * @param function the name of the function to run.
     * @return true if the function was run successfully, false otherwise.
     */
    public boolean runFunction(Entity entity, String function) {
        return runFunction(entity, function, null);
    }

    /**
     * Runs a function associated with an entity, a specified function name, and a grave.
     *
     * @param entity   the entity to run the function for.
     * @param function the name of the function to run.
     * @param grave    the grave associated with the function.
     * @return true if the function was run successfully, false otherwise.
     */
    public boolean runFunction(Entity entity, String function, Grave grave) {
        switch (function.toLowerCase()) {
            case "list" -> {
                UUID targetUUID = grave.getOwnerUUID();
                if (targetUUID == null) {
                    targetUUID = entity.getUniqueId();
                }
                plugin.getGUIManager().openGraveList(entity, targetUUID);
                return true;
            }
            case "menu" -> {
                if (entity instanceof Player player) {
                    if (!plugin.getPermissionManager().hasGrantedPermission("graves.gui", player.getPlayer()))  {
                        plugin.getEntityManager().sendMessage("message.permission-denied", entity, entity.getLocation(), grave);
                        return false;
                    }
                }
                plugin.getGUIManager().openGraveMenu(entity, grave);
                return true;
            }
            case "teleport", "teleportation" -> {
                if (entity instanceof Player player) {
                    if (!plugin.getPermissionManager().hasGrantedPermission("graves.teleport", player.getPlayer()))  {
                        plugin.getEntityManager().sendMessage("message.permission-denied", entity, entity.getLocation(), grave);
                        return false;
                    }
                }

                if (plugin.getConfigManager().getConfigSection("teleport.enabled", grave).getBoolean("teleport.enabled")
                        && (plugin.getPermissionManager().hasGrantedPermission("graves.teleport", ((Player) entity).getPlayer())
                        || plugin.getConfigManager().getConfigSection("teleport.enabled", grave).getBoolean("teleport.enabled")
                        && plugin.getPermissionManager().hasGrantedPermission("graves.teleport.world." + grave.getLocationDeath().getWorld().getName(), ((Player) entity).getPlayer())
                        || plugin.getPermissionManager().hasGrantedPermission("graves.bypass", ((Player) entity).getPlayer()))
                        || plugin.getPermissionManager().hasGrantedPermission("graves.teleport.bypass", ((Player) entity).getPlayer())) {

                    boolean isBypassOther =
                            (plugin.getPermissionManager().hasGrantedPermission("graves.bypass", ((Player) entity).getPlayer())
                                    && !grave.getOwnerUUID().equals(entity.getUniqueId()))
                                    || (plugin.getPermissionManager().hasGrantedPermission("graves.teleport.bypass", ((Player) entity).getPlayer())
                                    && !grave.getOwnerUUID().equals(entity.getUniqueId()));

                    if (isBypassOther) {
                        executeRegion(entity, () ->
                                CompatibilityTeleport.teleportSafely(entity, plugin.getGraveManager()
                                        .getGraveLocation(grave.getLocationDeath().add(1, 0, 1), grave), plugin));
                    } else {
                        plugin.getEntityManager().teleportEntity(
                                entity,
                                plugin.getGraveManager().getGraveLocationList(entity.getLocation(), grave).get(0),
                                grave
                        );
                    }
                } else {
                    plugin.getEntityManager().sendMessage("message.teleport-disabled", entity,
                            entity.getLocation(), grave);
                }
                return true;
            }
            case "protect", "protection" -> {
                if (entity instanceof Player player) {
                    if (!plugin.getPermissionManager().hasGrantedPermission("graves.protection", player.getPlayer()))  {
                        plugin.getEntityManager().sendMessage("message.permission-denied", entity, entity.getLocation(), grave);
                        return false;
                    }
                }

                GraveProtectionCreateEvent modern = new GraveProtectionCreateEvent(entity, grave);
                plugin.getServer().getPluginManager().callEvent(modern);

                com.ranull.graves.event.GraveProtectionCreateEvent legacy = new com.ranull.graves.event.GraveProtectionCreateEvent(entity, grave);
                plugin.getServer().getPluginManager().callEvent(legacy);

                if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
                    if (grave.getTimeProtectionRemaining() > 0 || grave.getTimeProtectionRemaining() < 0) {
                        plugin.getGraveManager().toggleGraveProtection(grave);
                        playPlayerSound("sound.protection-change", entity, grave);
                        plugin.getGUIManager().openGraveMenu(entity, grave, false);
                    }
                }
                return true;
            }
            case "abandoned" -> {
                GraveAbandonedEvent modern = new GraveAbandonedEvent(grave);
                plugin.getServer().getPluginManager().callEvent(modern);

                com.ranull.graves.event.GraveAbandonedEvent legacy = new com.ranull.graves.event.GraveAbandonedEvent(grave);
                plugin.getServer().getPluginManager().callEvent(legacy);

                if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
                    Location location = plugin.getGraveManager().getGraveLocation(entity.getLocation(), grave);
                    if (location != null) {
                        playPlayerSound("sound.abandoned", entity, grave);
                        plugin.getEntityManager().sendMessage("message.abandoned", entity, location, grave);
                        plugin.getGraveManager().abandonGrave(grave);
                    }
                }
                return true;
            }
            case "distance" -> {
                Player player = (entity instanceof Player p) ? p : null;
                if (player == null) return false;

                GraveCompassUseEvent modern = new GraveCompassUseEvent(player, grave);
                plugin.getServer().getPluginManager().callEvent(modern);

                com.ranull.graves.event.GraveCompassUseEvent legacy =
                        new com.ranull.graves.event.GraveCompassUseEvent(player, grave);
                plugin.getServer().getPluginManager().callEvent(legacy);

                if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
                    Location location = plugin.getGraveManager().getGraveLocation(entity.getLocation(), grave);
                    if (location != null) {
                        if (entity.getWorld().equals(location.getWorld())) {
                            plugin.getEntityManager().sendMessage("message.distance", entity, location, grave);
                        } else {
                            plugin.getEntityManager().sendMessage("message.distance-world", entity, location, grave);
                        }
                    }
                }
                return true;
            }
            case "open", "loot", "virtual" -> {
                if (entity.getLocation().getWorld() == grave.getLocationDeath().getWorld()) {
                    if (entity instanceof Player player) {
                        if (!plugin.getPermissionManager().hasGrantedPermission("graves.open", player.getPlayer()))  {
                            plugin.getEntityManager().sendMessage("message.permission-denied", entity, entity.getLocation(), grave);
                            return false;
                        }
                    }

                    double configMaxDistance = plugin.getConfigManager().getConfigSection("virtual.distance", grave).getDouble("virtual.distance");

                    Location graveLocation = plugin.getGraveManager().getGraveLocation(entity.getLocation(), grave);
                    if (graveLocation == null) {
                        graveLocation = grave.getLocationDeath();
                    }

                    if (graveLocation == null || graveLocation.getWorld() == null) {
                        plugin.getGraveManager().openGrave(entity, entity.getLocation(), grave);
                        return true;
                    }

                    if (graveLocation.getWorld() != entity.getLocation().getWorld()) {
                        plugin.getEntityManager().sendMessage("message.distance-virtual", entity, entity.getLocation(), grave);
                        return true;
                    }

                    double actualDistance = entity.getLocation().distance(graveLocation);
                    LivingEntity livingEntity = (entity instanceof LivingEntity le) ? le : null;

                    GraveVirtualOpenEvent virtualEvent = new GraveVirtualOpenEvent(
                            grave,
                            entity,
                            entity.getLocation(),
                            null,
                            null,
                            livingEntity,
                            null,
                            actualDistance,
                            configMaxDistance
                    );
                    plugin.getServer().getPluginManager().callEvent(virtualEvent);

                    if (virtualEvent.isCancelled()) {
                        return true;
                    }

                    double effectiveMaxDistance = virtualEvent.getMaxDistance();

                    if (effectiveMaxDistance < 0 || actualDistance <= effectiveMaxDistance) {
                        plugin.getGraveManager().openGrave(entity, entity.getLocation(), grave);
                    } else {
                        plugin.getEntityManager().sendMessage("message.distance-virtual", entity, graveLocation, grave);
                    }
                } else {
                    plugin.getEntityManager().sendMessage("message.distance-virtual", entity, entity.getLocation(), grave);
                }
                return true;
            }
            case "autoloot" -> {
                if (!plugin.getConfigManager().getConfigSection("drop.auto-loot.enabled", grave).getBoolean("drop.auto-loot.enabled", true)) return false;

                Location loc = entity.getLocation();

                if (entity instanceof Player player) {
                    if (!plugin.getPermissionManager().hasGrantedPermission("graves.autoloot", player.getPlayer()))  {
                        plugin.getEntityManager().sendMessage("message.permission-denied", entity, entity.getLocation(), grave);
                        return false;
                    }

                    if (player.getGameMode() == GameMode.SPECTATOR && !plugin.getPermissionManager().hasGrantedPermission("graves.spectator.bypass", player.getPlayer())) return false;
                }

                GraveAutoLootEvent modern =
                        new GraveAutoLootEvent(entity, loc, grave);
                plugin.getServer().getPluginManager().callEvent(modern);

                com.ranull.graves.event.GraveAutoLootEvent legacy =
                        new com.ranull.graves.event.GraveAutoLootEvent(entity, loc, grave);
                plugin.getServer().getPluginManager().callEvent(legacy);

                if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
                    plugin.getGraveManager().autoLootGrave(entity, loc, grave);

                    if (plugin.getIntegrationManager().hasNoteBlockAPI()) {
                        Player player = (Player) entity;
                        if (plugin.getIntegrationManager().getNoteBlockAPI().isSongPlayingForPlayer(player)) {
                            plugin.getIntegrationManager().getNoteBlockAPI().stopSongForPlayer(player);
                        }
                        if (plugin.getIntegrationManager().getNoteBlockAPI().isSongPlayingForAllPlayers()) {
                            plugin.getIntegrationManager().getNoteBlockAPI().stopSongForAllPlayers();
                        }
                    }
                }
                return true;
            }
            case "particle", "particles" -> {
                if (plugin.getConfigManager().getConfigSection("compass.particles.enabled", grave).getBoolean("compass.particles.enabled")) {
                    Player player = (entity instanceof Player p) ? p : null;
                    if (player == null) return false;

                    GraveParticleEvent modern = new GraveParticleEvent(player, grave);
                    plugin.getServer().getPluginManager().callEvent(modern);

                    com.ranull.graves.event.GraveParticleEvent legacy =
                            new com.ranull.graves.event.GraveParticleEvent(player, grave);
                    plugin.getServer().getPluginManager().callEvent(legacy);

                    if (!modern.isCancelled() || !modern.isAddon() || !legacy.isCancelled() || !legacy.isAddon()) {
                        Location location = plugin.getGraveManager().getGraveLocation(entity.getLocation(), grave);

                        if (location != null && entity.getLocation().getWorld() == grave.getLocationDeath().getWorld()) {
                            plugin.getParticleManager().startCompassParticleTrail(
                                    entity.getLocation(),
                                    grave.getLocationDeath(),
                                    CompatibilityParticleEnum.valueOf(Objects.requireNonNull(
                                                    plugin.getConfigManager().getConfigSection("compass.particles.particle", grave)
                                                            .getString("compass.particles.particle"))
                                            .toUpperCase()),
                                    plugin.getConfigManager().getConfigSection("compass.particles.count", grave)
                                            .getInt("compass.particles.count", 5),
                                    plugin.getConfigManager().getConfigSection("compass.particles.speed", grave)
                                            .getDouble("compass.particles.speed", 0.3),
                                    plugin.getConfigManager().getConfigSection("compass.particles.duration", grave)
                                            .getInt("compass.particles.duration"),
                                    entity.getUniqueId()
                            );
                        }
                    }
                }
                return true;
            }
            case "preview", "sneekpeak" -> {
                Location location = plugin.getGraveManager().getGraveLocation(entity.getLocation(), grave);
                if (location != null && entity.getLocation().getWorld() == grave.getLocationDeath().getWorld()) {
                    if (plugin.getConfigManager().getConfigSection("grave.preview", grave).getBoolean("grave.preview")) {
                        plugin.getGraveManager().openGrave(entity, entity.getLocation(), grave, true);
                    }
                }
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    /**
     * Checks if a player can open a specified grave.
     * Supports both Java and Bedrock players (via Geyser/Floodgate).
     *
     * @param player the player attempting to open the grave
     * @param grave  the grave to check
     * @return true if the player can open the grave, false otherwise
     */
    public boolean canOpenGrave(Player player, Grave grave) {
        if (plugin.getPermissionManager().hasGrantedPermission("graves.bypass", player.getPlayer())) {
            return true;
        }

        UUID playerId = plugin.getIntegrationManager().hasFloodgate()
                ? plugin.getIntegrationManager().getFloodgate().getNormalizedUUID(player)
                : player.getUniqueId();

        if (!grave.getProtection() || grave.getOwnerUUID() == null) {
            return true;
        }

        long timeRemaining = grave.getTimeProtectionRemaining();

        if (timeRemaining == 0) {
            return true;
        }

        GraveProtectionRole.GraveRole role = roles.getRole(grave, playerId);

        if (role == GraveProtectionRole.GraveRole.OWNER) {
            return plugin.getConfigManager().getConfigSection("protection.open.owner", grave).getBoolean("protection.open.owner");
        } else if (role == GraveProtectionRole.GraveRole.KILLER) {
            return plugin.getConfigManager().getConfigSection("protection.open.killer", grave).getBoolean("protection.open.killer");
        } else if (role == GraveProtectionRole.GraveRole.OTHER) {
            return plugin.getConfigManager().getConfigSection("protection.open.other", grave).getBoolean("protection.open.other");
        } else if (role == GraveProtectionRole.GraveRole.MISSING_OWNER) {
            return true;
        } else if (role == GraveProtectionRole.GraveRole.MISSING_OTHER) {
            return false;
        }

        return false;
    }

    /**
     * Spawns a zombie at a specified location, targeting a specified entity, and associated with a grave.
     *
     * @param location     the location to spawn the zombie.
     * @param entity       the entity associated with the zombie spawn.
     * @param targetEntity the entity to be targeted by the zombie.
     * @param grave        the grave associated with the zombie spawn.
     */
    public void spawnZombie(Location location, Entity entity, LivingEntity targetEntity, Grave grave) {
        if ((plugin.getConfigManager().getConfigSection("zombie.spawn-owner", grave).getBoolean("zombie.spawn-owner")
                && grave.getOwnerUUID().equals(entity.getUniqueId())
                || plugin.getConfigManager().getConfigSection("zombie.spawn-other", grave).getBoolean("zombie.spawn-other")
                && !grave.getOwnerUUID().equals(entity.getUniqueId()))) {
            spawnZombie(location, targetEntity, grave);
        }
    }

    /**
     * Spawns a zombie at a specified location, associated with a grave.
     *
     * @param location the location to spawn the zombie.
     * @param grave    the grave associated with the zombie spawn.
     */
    public void spawnZombie(Location location, Grave grave) {
        spawnZombie(location, null, grave);
    }

    @SuppressWarnings("deprecation")
    private void spawnZombie(Location location, LivingEntity targetEntity, Grave grave) {
        if (location == null || location.getWorld() == null || grave.getOwnerType() != EntityType.PLAYER) {
            return;
        }

        GraveZombieSpawnEvent modern = new GraveZombieSpawnEvent(location, targetEntity, grave);
        plugin.getServer().getPluginManager().callEvent(modern);

        com.ranull.graves.event.GraveZombieSpawnEvent legacy =
                new com.ranull.graves.event.GraveZombieSpawnEvent(location, targetEntity, grave);
        plugin.getServer().getPluginManager().callEvent(legacy);

        if (modern.isCancelled() || modern.isAddon() || legacy.isCancelled() || legacy.isAddon()) {
            return;
        }

        Location locCopy = location.clone();
        executeRegion(locCopy, () -> {
            try {
                World world = locCopy.getWorld();
                if (world != null) {
                    try {
                        world.playSound(locCopy, Objects.requireNonNull(CompatibilitySoundEnum.valueOf("BLOCK_BELL_USE")), 1.0f, 1.0f);
                    } catch (Exception e1) {
                        try {
                            world.playSound(locCopy, Objects.requireNonNull(CompatibilitySoundEnum.valueOf("BELL")), 1.0f, 1.0f);
                        } catch (Exception ignored) {
                            // no sound if bell not available
                        }
                    }

                    try {
                        plugin.getSchedulerManager().runTaskLater(locCopy, () -> {
                            try {
                                World w2 = locCopy.getWorld();
                                if (w2 == null) return;

                                try {
                                    w2.playSound(locCopy, Objects.requireNonNull(CompatibilitySoundEnum.valueOf("BLOCK_BELL_USE")), 1.0f, 0.75f);
                                } catch (Exception e2) {
                                    try {
                                        w2.playSound(locCopy, Objects.requireNonNull(CompatibilitySoundEnum.valueOf("BELL")), 1.0f, 0.75f);
                                    } catch (Exception ignored2) {
                                        // still no sound, just give up
                                    }
                                }
                            } catch (Exception ignored3) {
                                // ignored
                            }
                        }, 20L);
                    } catch (Throwable ignoredSched) {
                        // If your scheduler doesn't support region-delayed here, dong is skipped
                    }
                }
            } catch (Exception ignored) {
                // ignored
            }

            String zombieType = plugin.getConfigManager().getConfigSection("zombie.type", grave).getString("zombie.type", "ZOMBIE").toUpperCase();
            EntityType entityType = EntityType.ZOMBIE;
            try {
                entityType = EntityType.valueOf(zombieType);
            } catch (IllegalArgumentException ex) {
                plugin.debugMessage(zombieType + " is not a EntityType ENUM", 1);
            }

            if ("ZOMBIE".equals(entityType.name()) && MaterialUtil.isWater(locCopy.getBlock().getType())) {
                try {
                    entityType = EntityType.valueOf("DROWNED");
                } catch (IllegalArgumentException ignored) {
                }
            }

            Entity entity = locCopy.getWorld().spawnEntity(locCopy, entityType);

            if (entity instanceof LivingEntity livingEntity) {

                if (livingEntity.getEquipment() != null) {
                    if (plugin.getConfigManager().getConfigSection("zombie.owner-head", grave).getBoolean("zombie.owner-head")) {
                        livingEntity.getEquipment().setHelmet(plugin.getCompatibility().getSkullItemStack(grave, plugin));
                    }
                    livingEntity.getEquipment().setChestplate(null);
                    livingEntity.getEquipment().setLeggings(null);
                    livingEntity.getEquipment().setBoots(null);
                }

                livingEntity.setMetadata("GravesX", new FixedMetadataValue(plugin, true)); // don’t break other plugins

                double zombieHealth = plugin.getConfigManager().getConfigSection("zombie.health", grave).getDouble("zombie.health");
                if (zombieHealth >= 0.5) {
                    livingEntity.setMaxHealth(zombieHealth);
                    livingEntity.setHealth(zombieHealth);
                }

                if (!plugin.getConfigManager().getConfigSection("zombie.pickup", grave).getBoolean("zombie.pickup")) {
                    livingEntity.setCanPickupItems(false);
                }

                String zombieName = StringUtil.parseString(
                        plugin.getConfigManager().getConfigSection("zombie.name", grave)
                                .getString("zombie.name"),
                        locCopy, grave, plugin
                );

                if (!zombieName.isEmpty()) {
                    if (plugin.getIntegrationManager().hasMiniMessage()) {
                        livingEntity.setCustomName(MiniMessage.parseString(zombieName));
                    } else {
                        livingEntity.setCustomName(zombieName);
                    }
                }

                setDataByte(livingEntity, "graveZombie");
                setDataString(livingEntity, "graveUUID", grave.getUUID().toString());
                setDataString(livingEntity, "graveEntityType", grave.getOwnerType().name());
                runCommands("event.command.zombiespawn", targetEntity, locCopy, grave);

                if (grave.getPermissionList() != null && !grave.getPermissionList().isEmpty()) {
                    setDataString(livingEntity, "gravePermissionList",
                            String.join("|", grave.getPermissionList()));
                }

                if (livingEntity instanceof Mob mob) {
                    if (!targetEntity.isInvulnerable() && (!(targetEntity instanceof Player p) || p.getGameMode() != GameMode.CREATIVE)) {
                        mob.setTarget(targetEntity);
                    }
                }

                if (livingEntity instanceof Zombie zombie) {
                    if (zombie.isBaby()) zombie.setBaby(false);
                }
            }

            plugin.debugMessage("Zombie type " + getEntityName(entity) + " spawned for grave " + grave.getUUID(), 1);
        });
    }

    /**
     * Creates an armor stand at a specified location associated with a grave.
     *
     * @param location the location to create the armor stand.
     * @param grave    the grave associated with the armor stand.
     */
    public void createArmorStand(Location location, Grave grave) {
        // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
        if (!plugin.getVersionManager().is_v1_7()
                && plugin.getConfigManager().getConfigSection("armor-stand.enabled", grave).getBoolean("armor-stand.enabled")) {
            double offsetX = plugin.getConfigManager().getConfigSection("armor-stand.offset.x", grave).getDouble("armor-stand.offset.x");
            double offsetY = plugin.getConfigManager().getConfigSection("armor-stand.offset.y", grave).getDouble("armor-stand.offset.y");
            double offsetZ = plugin.getConfigManager().getConfigSection("armor-stand.offset.z", grave).getDouble("armor-stand.offset.z");
            Location loc = LocationUtil.roundLocation(location)
                    .add(offsetX + 0.5, offsetY, offsetZ + 0.5);

            loc.setYaw(grave.getYaw());
            loc.setPitch(grave.getPitch());

            if (loc.getWorld() != null) {
                executeRegion(loc, () -> {
                    Material material = Material.matchMaterial(plugin.getConfigManager().getConfigSection("armor-stand.material", grave)
                            .getString("armor-stand.material", "AIR"));

                    if (material != null && !MaterialUtil.isAir(material)) {
                        ItemStack itemStack = new ItemStack(material, 1);
                        ItemMeta itemMeta = itemStack.getItemMeta();
                        int customModelData = plugin.getConfigManager().getConfigSection("armor-stand.model-data", grave)
                                .getInt("armor-stand.model-data", -1);

                        if (itemMeta != null) {
                            CustomModelDataUtil.applyCustomModelData(itemMeta, customModelData);

                            itemStack.setItemMeta(itemMeta);
                            loc.getBlock().setType(Material.AIR);

                            ArmorStand armorStand = loc.getWorld().spawn(loc, ArmorStand.class);

                            createEntityData(loc, armorStand.getUniqueId(), grave.getUUID(),
                                    EntityData.Type.ARMOR_STAND);

                            boolean marker = plugin.getConfigManager().getConfigSection("armor-stand.marker", grave).getBoolean("armor-stand.marker");
                            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                            if (!plugin.getVersionManager().is_v1_7()) {
                                try {
                                    armorStand.setMarker(marker);
                                } catch (NoSuchMethodError ignored) {
                                }
                            }

                            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                            if (!plugin.getVersionManager().is_v1_7() && !plugin.getVersionManager().is_v1_8()) {
                                armorStand.setInvulnerable(true);
                            }

                            // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
                            if (plugin.getVersionManager().hasScoreboardTags()) {
                                armorStand.getScoreboardTags().add("graveArmorStand");
                                armorStand.getScoreboardTags().add("graveArmorStandUUID:" + grave.getUUID());
                            }

                            armorStand.setVisible(false);
                            armorStand.setGravity(false);
                            armorStand.setCustomNameVisible(false);
                            armorStand.setSmall(plugin.getConfigManager().getConfigSection("armor-stand.small", grave)
                                    .getBoolean("armor-stand.small"));

                            if (armorStand.getEquipment() != null) {
                                EquipmentSlot equipmentSlot = EquipmentSlot.HEAD;

                                try {
                                    equipmentSlot = EquipmentSlot.valueOf(plugin.getConfigManager().getConfigSection("armor-stand.slot", grave)
                                            .getString("armor-stand.slot", "HEAD"));
                                } catch (IllegalArgumentException ignored) {
                                }

                                armorStand.getEquipment().setItem(equipmentSlot, itemStack);
                            }
                        }
                    }
                });
            }
        }
    }

    /**
     * Creates an item frame at a specified location associated with a grave.
     *
     * @param location the location to create the item frame.
     * @param grave    the grave associated with the item frame.
     */
    public void createItemFrame(Location location, Grave grave) {
        if (plugin.getConfigManager().getConfigSection("item-frame.enabled", grave).getBoolean("item-frame.enabled")) {
            double offsetX = plugin.getConfigManager().getConfigSection("item-frame.offset.x", grave).getDouble("item-frame.offset.x");
            double offsetY = plugin.getConfigManager().getConfigSection("item-frame.offset.y", grave).getDouble("item-frame.offset.y");
            double offsetZ = plugin.getConfigManager().getConfigSection("item-frame.offset.z", grave).getDouble("item-frame.offset.z");
            Location loc = LocationUtil.roundLocation(location).add(offsetX + 0.5, offsetY, offsetZ + 0.5);

            loc.setYaw(grave.getYaw());
            loc.setPitch(grave.getPitch());

            if (loc.getWorld() != null) {
                executeRegion(loc, () -> {
                    Material material = Material.matchMaterial(plugin.getConfigManager().getConfigSection("item-frame.material", grave)
                            .getString("item-frame.material", "AIR"));

                    if (material != null && !MaterialUtil.isAir(material)) {
                        ItemStack itemStack = new ItemStack(material, 1);
                        ItemMeta itemMeta = itemStack.getItemMeta();
                        int customModelData = plugin.getConfigManager().getConfigSection("item-frame.model-data", grave)
                                .getInt("item-frame.model-data", -1);

                        if (itemMeta != null) {
                            CustomModelDataUtil.applyCustomModelData(itemMeta, customModelData);

                            itemStack.setItemMeta(itemMeta);
                            loc.getBlock().setType(Material.AIR);

                            ItemFrame itemFrame = loc.getWorld().spawn(loc, ItemFrame.class);

                            itemFrame.setFacingDirection(BlockFace.UP);
                            itemFrame.setRotation(BlockFaceUtil.getBlockFaceRotation(BlockFaceUtil
                                    .getYawBlockFace(loc.getYaw())));
                            itemFrame.setVisible(false);
                            itemFrame.setGravity(false);
                            itemFrame.setCustomNameVisible(false);
                            itemFrame.setItem(itemStack);

                            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                            if (!plugin.getVersionManager().is_v1_7() && !plugin.getVersionManager().is_v1_8()) {
                                itemFrame.setInvulnerable(true);
                            }

                            if (plugin.getVersionManager().hasScoreboardTags()) {
                                itemFrame.getScoreboardTags().add("graveItemFrame");
                                itemFrame.getScoreboardTags().add("graveItemFrameUUID:" + grave.getUUID());
                            }

                            createEntityData(loc, itemFrame.getUniqueId(), grave.getUUID(),
                                    EntityData.Type.ITEM_FRAME);
                        }
                    }
                });
            }
        }
    }

    /**
     * Removes all entities associated with a grave.
     *
     * @param grave the grave whose entities to remove.
     */
    public void removeEntity(Grave grave) {
        removeEntity(getEntityDataMap(getLoadedEntityDataList(grave)));
    }

    /**
     * Removes a map of entity data and their associated entities.
     *
     * @param entityDataMap the map of entity data and entities to remove.
     */
    public void removeEntity(Map<EntityData, Entity> entityDataMap) {
        List<EntityData> entityDataList = new ArrayList<>();

        for (Map.Entry<EntityData, Entity> entry : entityDataMap.entrySet()) {
            if (entry.getKey().getType() == EntityData.Type.ARMOR_STAND
                    || entry.getKey().getType() == EntityData.Type.ITEM_FRAME
                    || entry.getKey().getType() == EntityData.Type.HOLOGRAM) {
                Entity e = entry.getValue();
                executeRegion(e, e::remove);
                entityDataList.add(entry.getKey());
            }
        }

        plugin.getDataManager().removeEntityData(entityDataList);
    }

    /**
     * Retrieves a map of equipment slots and their corresponding item stacks for a living entity and grave.
     *
     * @param livingEntity the living entity to retrieve the equipment for.
     * @param grave        the grave associated with the equipment.
     * @return a map of equipment slots and their corresponding item stacks.
     */
    public Map<EquipmentSlot, ItemStack> getEquipmentMap(LivingEntity livingEntity, Grave grave) {
        Map<EquipmentSlot, ItemStack> equipmentSlotItemStackMap = new HashMap<>();

        if (livingEntity.getEquipment() != null) {
            EntityEquipment entityEquipment = livingEntity.getEquipment();

            if (entityEquipment.getHelmet() != null
                    && grave.getInventory().contains(entityEquipment.getHelmet())) {
                equipmentSlotItemStackMap.put(EquipmentSlot.HEAD, entityEquipment.getHelmet());
            }

            if (entityEquipment.getChestplate() != null
                    && grave.getInventory().contains(entityEquipment.getChestplate())) {
                equipmentSlotItemStackMap.put(EquipmentSlot.CHEST, entityEquipment.getChestplate());
            }

            if (entityEquipment.getLeggings() != null
                    && grave.getInventory().contains(entityEquipment.getLeggings())) {
                equipmentSlotItemStackMap.put(EquipmentSlot.LEGS, entityEquipment.getLeggings());
            }

            if (entityEquipment.getBoots() != null
                    && grave.getInventory().contains(entityEquipment.getBoots())) {
                equipmentSlotItemStackMap.put(EquipmentSlot.FEET, entityEquipment.getBoots());
            }

            // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
            if (plugin.getVersionManager().hasSecondHand()) {
                if (entityEquipment.getItemInMainHand().getType() != Material.AIR
                        && grave.getInventory().contains(entityEquipment.getItemInMainHand())) {
                    equipmentSlotItemStackMap.put(EquipmentSlot.HAND, entityEquipment.getItemInMainHand());
                }

                if (entityEquipment.getItemInOffHand().getType() != Material.AIR
                        && grave.getInventory().contains(entityEquipment.getItemInOffHand())) {
                    equipmentSlotItemStackMap.put(EquipmentSlot.OFF_HAND, entityEquipment.getItemInOffHand());
                }
            } else {
                if (entityEquipment.getItemInHand().getType() != Material.AIR
                        && grave.getInventory().contains(entityEquipment.getItemInHand())) {
                    equipmentSlotItemStackMap.put(EquipmentSlot.HAND, entityEquipment.getItemInHand());
                }
            }
        }

        return equipmentSlotItemStackMap;
    }

    /**
     * Returns the name of the specified entity.
     * <p>
     * This method handles different types of entities, including players and other entities, with legacy support for older versions of Minecraft.
     * </p>
     *
     * @param entity the {@link Entity} whose name is to be retrieved
     * @return the name of the entity, or "null" if the entity is null
     */
    @SuppressWarnings("redundant")
    public String getEntityName(Entity entity) {
        if (entity != null) {
            if (entity instanceof Player player) {
                return player.getName(); // Need redundancy for legacy support
            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
            } else if (!plugin.getVersionManager().is_v1_7()) {
                return entity.getName();
            }
            return StringUtil.format(entity.getType().toString());
        }
        return "null";
    }

    /**
     * Checks if the specified entity has a persistent data string with the given key.
     * <p>
     * The method checks for persistent data if supported; otherwise, it checks for metadata.
     * </p>
     *
     * @param entity the {@link Entity} to check
     * @param string the key of the persistent data or metadata
     * @return {@code true} if the entity has the specified data string; {@code false} otherwise
     */
    public boolean hasDataString(Entity entity, String string) {
        return plugin.getVersionManager().hasPersistentData()
                ? entity.getPersistentDataContainer().has(new NamespacedKey(plugin, string), PersistentDataType.STRING)
                : entity.hasMetadata(string);
    }

    /**
     * Checks if the specified entity has a persistent data byte with the given key.
     * <p>
     * The method checks for persistent data if supported; otherwise, it checks for metadata.
     * </p>
     *
     * @param entity the {@link Entity} to check
     * @param string the key of the persistent data or metadata
     * @return {@code true} if the entity has the specified data byte; {@code false} otherwise
     */
    public boolean hasDataByte(Entity entity, String string) {
        return plugin.getVersionManager().hasPersistentData()
                ? entity.getPersistentDataContainer().has(new NamespacedKey(plugin, string), PersistentDataType.BYTE)
                : entity.hasMetadata(string);
    }

    /**
     * Retrieves the persistent data string associated with the given key from the specified entity.
     * <p>
     * If persistent data is supported, it retrieves the string from the persistent data container; otherwise, it retrieves it from metadata.
     * </p>
     *
     * @param entity the {@link Entity} to retrieve data from
     * @param key the key of the persistent data or metadata
     * @return the data string associated with the key, or {@code null} if not found
     */
    public String getDataString(Entity entity, String key) {
        if (plugin.getVersionManager().hasPersistentData()
                && entity.getPersistentDataContainer().has(new NamespacedKey(plugin, key), PersistentDataType.STRING)) {
            return entity.getPersistentDataContainer().get(new NamespacedKey(plugin, key), PersistentDataType.STRING);
        } else {
            return entity.getMetadata(key).toString();
        }
    }

    /**
     * Sets a persistent data string for the specified entity with the given key.
     * <p>
     * If persistent data is supported, it sets the string in the persistent data container; otherwise, it sets it in metadata.
     * </p>
     *
     * @param entity the {@link Entity} to set data for
     * @param key the key of the persistent data or metadata
     * @param string the data string to set
     */
    public void setDataString(Entity entity, String key, String string) {
        if (plugin.getVersionManager().hasPersistentData()) {
            entity.getPersistentDataContainer().set(new NamespacedKey(plugin, key), PersistentDataType.STRING, string);
        } else {
            entity.setMetadata(key, new FixedMetadataValue(plugin, string));
        }
    }

    /**
     * Sets a persistent data byte for the specified entity with the given key.
     * <p>
     * If persistent data is supported, it sets the byte in the persistent data container; otherwise, it sets it in metadata.
     * </p>
     *
     * @param entity the {@link Entity} to set data for
     * @param key the key of the persistent data or metadata
     */
    public void setDataByte(Entity entity, String key) {
        if (plugin.getVersionManager().hasPersistentData()) {
            entity.getPersistentDataContainer().set(new NamespacedKey(plugin, key), PersistentDataType.BYTE, (byte) 1);
        } else {
            entity.setMetadata(key, new FixedMetadataValue(plugin, (byte) 1));
        }
    }

    /**
     * Retrieves a {@link Grave} object from the persistent data or metadata of the specified entity.
     * <p>
     * The method checks if persistent data is supported and looks for a "graveUUID" key. If not found, it checks for metadata.
     * </p>
     *
     * @param entity the {@link Entity} from which to retrieve the grave
     * @return the {@link Grave} associated with the entity, or {@code null} if not found
     */
    public Grave getGraveFromEntityData(Entity entity) {
        if (plugin.getVersionManager().hasPersistentData()
                && entity.getPersistentDataContainer()
                .has(new NamespacedKey(plugin, "graveUUID"), PersistentDataType.STRING)) {
            return plugin.getCacheManager().getGraveMap().get(UUIDUtil.getUUID(
                    entity.getPersistentDataContainer().get(new NamespacedKey(plugin, "graveUUID"), PersistentDataType.STRING)));
        } else if (entity.hasMetadata("graveUUID")) {
            List<MetadataValue> metadataValue = entity.getMetadata("graveUUID");
            if (!metadataValue.isEmpty()) {
                return plugin.getCacheManager().getGraveMap().get(UUIDUtil.getUUID(metadataValue.get(0).asString()));
            }
        }
        return null;
    }

    private void executeRegion(Location loc, Runnable task) {
        var sched = plugin.getSchedulerManager();
        if (sched != null) {
            sched.execute(loc, task);
        } else {
            plugin.getSchedulerManager().runTask(task);
        }
    }

    private void executeRegion(Entity entity, Runnable task) {
        var sched = plugin.getSchedulerManager();
        if (sched != null) {
            sched.execute(entity, task);
        } else {
            plugin.getSchedulerManager().runTask(task);
        }
    }


    private void handleResolvedTeleport(Entity entity, Location base, Grave grave, Location target, Location initialLocation) {
        long delaySeconds = plugin.getConfigManager().getConfigSection("teleport.delay", grave).getLong("teleport.delay");

        if (entity instanceof Player player) {
            GraveTeleportEvent modern = new GraveTeleportEvent(grave, player);
            plugin.getServer().getPluginManager().callEvent(modern);

            com.ranull.graves.event.GraveTeleportEvent legacyTeleport = new com.ranull.graves.event.GraveTeleportEvent(grave, player);
            plugin.getServer().getPluginManager().callEvent(legacyTeleport);

            if (modern.isCancelled() || modern.isAddon() || legacyTeleport.isCancelled() || legacyTeleport.isAddon()) {
                return;
            }

            boolean bypass = plugin.getPermissionManager().hasGrantedPermission("graves.teleport.delay-bypass", player);

            if (!bypass && delaySeconds > 0L) {
                BossBar bossBar;

                if (plugin.getIntegrationManager().hasMiniMessage()) {
                    String mmText = StringUtil.parseString(plugin.getLanguageManager().get(player, "message.teleport-waiting"), base, grave, plugin);

                    bossBar = plugin.getServer().createBossBar(MiniMessage.parseString(mmText), BarColor.RED, BarStyle.SOLID);
                } else {
                    bossBar = plugin.getServer().createBossBar(StringUtil.parseString(plugin.getLanguageManager().get(player, "message.teleport-waiting"), base, grave, plugin), BarColor.RED, BarStyle.SOLID);
                }

                bossBar.addPlayer(player);

                int[] secondsLeft = {
                        (int) Math.min(Integer.MAX_VALUE, Math.max(0L, delaySeconds))
                };

                Object[] cancelRef = new Object[1];

                Runnable tick = () -> {
                    if (!player.isOnline()) {
                        bossBar.removeAll();

                        if (cancelRef[0] != null) {
                            ((Runnable) cancelRef[0]).run();
                        }
                        return;
                    }

                    Location now = player.getLocation();

                    boolean moved = plugin.getConfig().getBoolean("teleport.strict")
                            ? !now.equals(initialLocation)
                            : !now.getBlock().equals(initialLocation.getBlock());

                    if (moved) {
                        bossBar.removeAll();

                        plugin.getEntityManager().sendMessage("message.teleport-cancelled", player, now, grave);

                        if (cancelRef[0] != null) {
                            ((Runnable) cancelRef[0]).run();
                        }
                        return;
                    }

                    if (secondsLeft[0] > 0) {
                        double progress = (double) secondsLeft[0] / (double) Math.max(1L, delaySeconds);

                        bossBar.setProgress(Math.max(0.0, Math.min(1.0, progress)));

                        secondsLeft[0]--;
                        return;
                    }

                    Location from = player.getLocation().clone();

                    CompatibilityTeleport.teleportSafely(player, target, plugin).whenComplete((ok, exception) -> {
                        executeRegion(player, () -> {
                            try {
                                if (exception == null && Boolean.TRUE.equals(ok)) {
                                    Location actualTo = player.getLocation().clone();

                                    firePostTeleportAndRollbackIfCancelled(grave, player, from, actualTo);

                                    Location playerLoc = player.getLocation();
                                    boolean cancelTeleport = false;

                                    World playerWorld = playerLoc.getWorld();
                                    World fromWorld = from.getWorld();

                                    if (playerWorld != null && playerWorld.equals(fromWorld)) {
                                        cancelTeleport = playerLoc.distanceSquared(from) > 0.01D;
                                    }

                                    if (cancelTeleport) {
                                        plugin.getEntityManager().sendMessage("message.teleport-cancelled", player, from, grave);
                                    } else {
                                        plugin.getEntityManager().sendMessage("message.teleport", player, actualTo, grave);

                                        plugin.getEntityManager().playPlayerSound("sound.teleport", player, actualTo, grave);
                                    }
                                } else {
                                    plugin.getEntityManager().sendMessage("message.teleport-cancelled", player, player.getLocation(), grave);
                                }
                            } finally {
                                bossBar.removeAll();

                                if (cancelRef[0] != null) {
                                    ((Runnable) cancelRef[0]).run();
                                }
                            }
                        });
                    });
                };

                SchedulerManager.Task task =
                        plugin.getSchedulerManager().returnable().runTaskTimer(() -> executeRegion(player, tick), 0L, 20L);

                cancelRef[0] = (Runnable) task::cancel;

            } else {
                boolean strict = plugin.getConfig().getBoolean("teleport.strict");

                boolean samePos = strict ? player.getLocation().equals(initialLocation) : player.getLocation().getBlock().equals(initialLocation.getBlock());

                if (!samePos) {
                    plugin.getEntityManager().sendMessage("message.teleport-cancelled", player, player.getLocation(), grave);
                    return;
                }

                Location from = player.getLocation().clone();

                CompatibilityTeleport.teleportSafely(player, target, plugin).whenComplete((ok, exception) -> {
                    executeRegion(player, () -> {
                        if (exception == null && Boolean.TRUE.equals(ok)) {
                            Location actualTo = player.getLocation().clone();

                            firePostTeleportAndRollbackIfCancelled(grave, player, from, actualTo);

                            Location current = player.getLocation();

                            if (current.getWorld() != null && current.getWorld().equals(from.getWorld()) && current.distanceSquared(from) < 0.01D) {
                                plugin.getEntityManager().sendMessage("message.teleport-cancelled", player, from, grave);
                            } else {
                                plugin.getEntityManager().sendMessage("message.teleport", player, actualTo, grave);

                                plugin.getEntityManager().playPlayerSound("sound.teleport", player, actualTo, grave);
                            }
                        } else {
                            plugin.getEntityManager().sendMessage("message.teleport-cancelled", player, player.getLocation(), grave);
                        }
                    });
                });
            }

        } else {
            GraveTeleportEvent modern = new GraveTeleportEvent(grave, entity);
            plugin.getServer().getPluginManager().callEvent(modern);

            com.ranull.graves.event.GraveTeleportEvent legacyTeleport = new com.ranull.graves.event.GraveTeleportEvent(grave, entity);
            plugin.getServer().getPluginManager().callEvent(legacyTeleport);

            if (modern.isCancelled() || modern.isAddon() || legacyTeleport.isCancelled() || legacyTeleport.isAddon()) {
                return;
            }

            Runnable doTeleport = () -> executeRegion(entity, () -> {
                if (!entity.isValid()) {
                    return;
                }

                Location from = entity.getLocation().clone();

                CompatibilityTeleport.teleportSafely(entity, target, plugin).whenComplete((ok, exception) -> {
                    executeRegion(entity, () -> {
                        if (!entity.isValid()) {
                            return;
                        }

                        if (exception == null && Boolean.TRUE.equals(ok)) {
                            Location actualTo = entity.getLocation().clone();

                            firePostTeleportAndRollbackIfCancelled(grave, entity, from, actualTo);

                            if (!entity.isValid()) {
                                return;
                            }

                            Location current = entity.getLocation();

                            if (current.getWorld() != null && current.getWorld().equals(from.getWorld()) && current.distanceSquared(from) < 0.01D) {
                                plugin.getEntityManager().sendMessage("message.teleport-cancelled", entity, from, grave);
                            } else {
                                plugin.getEntityManager().sendMessage("message.teleport", entity, actualTo, grave);
                            }
                        } else {
                            plugin.getEntityManager().sendMessage("message.teleport-cancelled", entity, entity.getLocation(), grave);
                        }
                    });
                });
            });

            if (delaySeconds > 0L) {
                plugin.getSchedulerManager().runTaskLater(doTeleport, delaySeconds * 20L);
            } else {
                doTeleport.run();
            }
        }
    }
}