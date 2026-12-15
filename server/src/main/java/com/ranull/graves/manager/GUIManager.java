package com.ranull.graves.manager;

import com.ranull.graves.Graves;
import com.ranull.graves.compatibility.CompatibilityInventoryView;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.inventory.GraveList;
import com.ranull.graves.inventory.GraveMenu;
import com.ranull.graves.type.Grave;
import com.ranull.graves.util.InventoryUtil;
import com.ranull.graves.util.StringUtil;
import dev.cwhead.GravesX.proxy.NetworkGrave;
import dev.cwhead.GravesX.proxy.ProxyBridge;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * The GUIManager class is responsible for managing the graphical user interfaces related to graves.
 */
public class GUIManager {
    private static final int MAX_LIST_SIZE = 54;

    private final Graves plugin;

    /**
     * Initializes a new instance of the GUIManager class.
     *
     * @param plugin The plugin instance.
     */
    public GUIManager(Graves plugin) {
        this.plugin = plugin;
    }

    /**
     * Opens the grave list for an entity.
     *
     * @param entity The entity to open the grave list for.
     */
    public void openGraveList(Entity entity) {
        openGraveList(entity, entity.getUniqueId(), true);
    }

    /**
     * Opens the grave list for an entity with a sound option.
     *
     * @param entity The entity to open the grave list for.
     * @param sound  Whether to play a sound.
     */
    public void openGraveList(Entity entity, boolean sound) {
        openGraveList(entity, entity.getUniqueId(), sound);
    }

    /**
     * Opens the grave list for an entity based on another entity's UUID.
     *
     * @param entity  The entity to open the grave list for.
     * @param entity2 The entity whose UUID will be used.
     */
    public void openGraveList(Entity entity, Entity entity2) {
        openGraveList(entity, entity2.getUniqueId(), true);
    }

    /**
     * Opens the grave list for an entity based on a UUID.
     *
     * @param entity The entity to open the grave list for.
     * @param uuid   The UUID to use.
     */
    public void openGraveList(Entity entity, UUID uuid) {
        openGraveList(entity, uuid, true);
    }

    /**
     * Refreshes the menus for all online players.
     */
    @SuppressWarnings("ConstantConditions")
    public void refreshMenus() {
        if (plugin.isEnabled()) {
            for (Player player : plugin.getServer().getOnlinePlayers()) {
                InventoryView openInventory = player.getOpenInventory();
                // Mohist might return null even when Bukkit shouldn't.
                if (openInventory != null) {
                    Inventory topInventory = CompatibilityInventoryView.getTopInventory(openInventory);

                    if (topInventory.getHolder() instanceof GraveList graveList) {
                        setGraveListItems(topInventory, graveList);
                    } else if (topInventory.getHolder() instanceof GraveMenu graveMenu) {
                        setGraveMenuItems(topInventory, graveMenu.getGrave());
                    }
                }
            }
        }
    }

    /**
     * This method schedules the per-player refresh on the player's region thread using an
     * anchor at the player's current location.
     */
    public void refreshMenusSafely() {
        List<Player> players = new ArrayList<>(plugin.getServer().getOnlinePlayers());
        if (players.isEmpty()) return;

        for (Player player : players) {
            if (player == null || !player.isOnline()) continue;

            Location loc;
            try {
                loc = player.getLocation();
            } catch (Throwable t) {
                continue;
            }
            if (loc.getWorld() == null) continue;

            Location anchor = new Location(loc.getWorld(), loc.getX(), loc.getY(), loc.getZ());

            plugin.getSchedulerManager().execute(anchor, () -> {
                if (!player.isOnline()) return;

                InventoryView openInventory;
                try {
                    openInventory = player.getOpenInventory();
                } catch (Throwable t) {
                    return;
                }
                Inventory topInventory = CompatibilityInventoryView.getTopInventory(openInventory);

                if (topInventory == null) return;

                try {
                    InventoryHolder holder = topInventory.getHolder();

                    if (holder instanceof GraveList graveList) {
                        setGraveListItems(topInventory, graveList);
                    } else if (holder instanceof GraveMenu graveMenu) {
                        setGraveMenuItems(topInventory, graveMenu.getGrave());
                    }
                } catch (IllegalStateException threadCheck) {
                    // Folia thread-check ("Cannot read world asynchronously") - skip this refresh.
                    plugin.debugMessage("Skipping menu refresh for " + player.getName() + ": " + threadCheck.getMessage(), 2);
                } catch (Throwable ignored) {
                    // Keep menu refresh resilient; we don't want one bad inventory to break the tick.
                }
            });
        }
    }

    /**
     * Opens the grave list for an entity based on a UUID with a sound option.
     *
     * @param entity The entity to open the grave list for.
     * @param uuid   The UUID to use.
     * @param sound  Whether to play a sound.
     */
    public void openGraveList(Entity entity, UUID uuid, boolean sound) {
        if (!(entity instanceof Player player))
            return;

        // A player's own list also shows their graves on the rest of the proxy network, when there is one.
        ProxyBridge bridge = plugin.getProxyBridge();
        if (bridge != null && player.getUniqueId().equals(uuid) && bridge.isNetworkListAvailable(player)) {
            bridge.requestNetworkList(player, networkGraves -> openGraveList(player, uuid, sound, networkGraves));
            return;
        }

        openGraveList(player, uuid, sound, Collections.emptyList());
    }

    /**
     * Opens the grave list for a player, with the given graves from other servers after the local ones.
     *
     * @param player        The player to open the grave list for.
     * @param uuid          The owner of the graves.
     * @param sound         Whether to play a sound.
     * @param networkGraves Graves on other servers of the proxy network (may be empty).
     */
    public void openGraveList(Player player, UUID uuid, boolean sound, List<NetworkGrave> networkGraves) {
        List<String> permissionList = plugin.getPermissionList(player);
        List<Grave> playerGraveList = plugin.getGraveManager().getGraveList(uuid);

        int room = Math.max(0, MAX_LIST_SIZE - playerGraveList.size());
        List<NetworkGrave> shownNetwork = networkGraves.size() > room ? networkGraves.subList(0, room) : networkGraves;

        if (!playerGraveList.isEmpty() || !shownNetwork.isEmpty()) {
            GraveList graveList = new GraveList(uuid, playerGraveList, shownNetwork);
            int size = InventoryUtil.getInventorySize(playerGraveList.size() + shownNetwork.size());
            Inventory inventory;

            if (plugin.getIntegrationManager().hasMiniMessage()) {
                String guiTitle = StringUtil.parseString(
                        plugin.getConfigManager().getConfigSection("gui.menu.list.title", player, permissionList)
                                .getString("gui.menu.list.title", "Graves Main Menu"),
                        player, plugin
                );
                String guiNew = MiniMessage.convertLegacyToMiniMessage(guiTitle);
                inventory = plugin.getServer().createInventory(
                        graveList,
                        size,
                        MiniMessage.parseString(guiNew)
                );
            } else {
                inventory = plugin.getServer().createInventory(
                        graveList,
                        size,
                        StringUtil.parseString(
                                plugin.getConfigManager().getConfigSection("gui.menu.list.title", player, permissionList)
                                        .getString("gui.menu.list.title", "Graves Main Menu"),
                                player, plugin
                        )
                );
            }

            graveList.setInventory(inventory);
            setGraveListItems(inventory, graveList);
            player.openInventory(graveList.getInventory());

            if (sound) {
                plugin.getEntityManager().playPlayerSound("sound.menu-open", player, permissionList);
            }
        } else {
            plugin.getEntityManager().sendMessage("message.empty", player, permissionList);
        }
    }

    /**
     * Sets the grave list items in the inventory based on a UUID.
     *
     * @param inventory The inventory to set the items in.
     * @param uuid      The UUID to use.
     */
    public void setGraveListItems(Inventory inventory, UUID uuid) {
        setGraveListItems(inventory, plugin.getGraveManager().getGraveList(uuid));
    }

    /**
     * Sets the grave list items in the inventory based on a list of graves.
     *
     * @param inventory The inventory to set the items in.
     * @param graveList The list of graves to use.
     */
    public void setGraveListItems(Inventory inventory, List<Grave> graveList) {
        inventory.clear();

        int count = 1;
        for (Grave grave : graveList) {
            inventory.addItem(plugin.getItemStackManager().createGraveListItemStack(count, grave));
            count++;
        }
    }

    /**
     * Refills a grave list inventory from its holder: the owner's current local graves, then any graves on
     * other servers. The holder's local list is updated too, so slot lookups match what is shown.
     *
     * @param inventory The inventory to set the items in.
     * @param graveList The holder of the inventory.
     */
    public void setGraveListItems(Inventory inventory, GraveList graveList) {
        List<Grave> local = plugin.getGraveManager().getGraveList(graveList.getUUID());
        graveList.setGraveList(local);
        setGraveListItems(inventory, local);

        List<NetworkGrave> network = graveList.getNetworkGraveList();
        if (network.isEmpty())
            return;

        Player viewer = plugin.getServer().getPlayer(graveList.getUUID());
        boolean canTeleport = viewer != null
                && plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport", viewer);

        for (NetworkGrave grave : network) {
            inventory.addItem(plugin.getItemStackManager().createNetworkGraveListItemStack(grave, viewer, canTeleport));
        }
    }

    /**
     * Opens the grave menu for an entity and grave.
     *
     * @param entity The entity to open the grave menu for.
     * @param grave  The grave to open the menu for.
     */
    public void openGraveMenu(Entity entity, Grave grave) {
        openGraveMenu(entity, grave, true);
    }

    /**
     * Opens the grave menu for an entity and grave with a sound option.
     *
     * @param entity The entity to open the grave menu for.
     * @param grave  The grave to open the menu for.
     * @param sound  Whether to play a sound.
     */
    public void openGraveMenu(Entity entity, Grave grave, boolean sound) {
        if (entity instanceof Player player) {
            GraveMenu graveMenu = new GraveMenu(grave);
            String localizedTitle = StringUtil.parseString(
                    plugin.getLanguageManager().get(player, "message.gui.title"), grave, plugin);
            String title = plugin.getIntegrationManager().hasMiniMessage()
                    ? MiniMessage.parseString(localizedTitle) : localizedTitle;

            int size = computeGraveMenuSize(grave);

            Inventory inventory = plugin.getServer().createInventory(graveMenu, size, title);

            setGraveMenuItems(inventory, grave);
            graveMenu.setInventory(inventory);
            player.openInventory(graveMenu.getInventory());

            if (sound) {
                plugin.getEntityManager().playPlayerSound("sound.menu-open", player, grave);
            }
        }
    }

    /**
     * Sets the grave menu items in the inventory based on a grave.
     *
     * @param inventory The inventory to set the items in.
     * @param grave     The grave to use.
     */
    public void setGraveMenuItems(Inventory inventory, Grave grave) {
        inventory.clear();

        ConfigurationSection configurationSection = plugin.getConfigManager()
                .getConfigSection("gui.menu.grave.slot", grave)
                .getConfigurationSection("gui.menu.grave.slot");

        if (configurationSection != null) {
            for (String string : configurationSection.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(string);

                    if (slot < 0 || slot >= inventory.getSize()) {
                        plugin.debugMessage("[GUI] Grave menu slot " + slot + " out of bounds (size=" + inventory.getSize() + "). Check gui.menu.grave.slot." + slot, 2);
                        continue;
                    }

                    if (plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".enabled", grave).getBoolean("gui.menu.grave.slot." + slot + ".enabled")) {
                        inventory.setItem(slot, plugin.getItemStackManager().createGraveMenuItemStack(slot, grave));
                    }
                } catch (NumberFormatException exception) {
                    plugin.debugMessage(string + " is not an int", 1);
                }
            }
        }
    }

    /**
     * Computes the inventory size needed to fit the configured grave menu slots.
     * Rounds up to a multiple of 9 and clamps to 54.
     */
    private int computeGraveMenuSize(Grave grave) {
        ConfigurationSection slots = plugin.getConfigManager().getConfigSection("gui.menu.grave.slot", grave).getConfigurationSection("gui.menu.grave.slot");

        int maxSlot = -1;

        if (slots != null) {
            for (String key : slots.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(key);
                    if (slot < 0) continue;

                    boolean enabled = plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".enabled", grave).getBoolean("gui.menu.grave.slot." + slot + ".enabled");

                    if (enabled) {
                        maxSlot = Math.max(maxSlot, slot);
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }

        int required = Math.max(9, (maxSlot >= 0 ? (maxSlot + 1) : 9));

        int size = ((required + 8) / 9) * 9;

        if (size > 54) {
            plugin.getLogger().warning("[GUI] Grave menu requires " + size + " slots (maxSlot=" + maxSlot + "). Clamping to 54.");
            size = 54;
        }

        return size;
    }
}