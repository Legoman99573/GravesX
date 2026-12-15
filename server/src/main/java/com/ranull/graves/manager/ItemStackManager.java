package com.ranull.graves.manager;

import com.ranull.graves.Graves;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.type.Grave;
import com.ranull.graves.util.StringUtil;
import dev.cwhead.GravesX.proxy.NetworkGrave;
import dev.cwhead.GravesX.proxy.ProxyBridge;
import dev.cwhead.GravesX.util.CustomModelDataUtil;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Manages the creation and manipulation of ItemStacks related to graves.
 */
public class ItemStackManager extends EntityDataManager {
    /**
     * The main plugin instance associated with Graves.
     * <p>
     * This {@link Graves} instance represents the core plugin that this Graves is part of. It provides access
     * to the plugin's functionality, configuration, and other services.
     * </p>
     */
    private final Graves plugin;

    /**
     * Initializes a new instance of the ItemStackManager class.
     *
     * @param plugin The plugin instance.
     */
    public ItemStackManager(Graves plugin) {
        super(plugin);
        this.plugin = plugin;
    }

    /**
     * Creates an ItemStack representing the obituary of a grave.
     *
     * @param grave The grave to create an obituary for.
     * @return The created ItemStack.
     */
    public ItemStack getGraveObituary(Grave grave) {
        ItemStack itemStack = new ItemStack(Material.WRITTEN_BOOK, 1);
        BookMeta bookMeta = (BookMeta) itemStack.getItemMeta();
        Enchantment durability = plugin.getVersionManager().getEnchantmentForVersion("DURABILITY");

        if (bookMeta == null) {
            return itemStack;
        }

        if (plugin.getIntegrationManager().hasMiniMessage()) {
            List<String> lineList = new ArrayList<>();
            List<String> loreList = new ArrayList<>();

            for (String lore : plugin.getConfigManager().getConfigSection("obituary.line", grave).getStringList("obituary.line")) {
                lineList.add(MiniMessage.convertLegacyToMiniMessage(
                        StringUtil.parseString(lore, grave.getLocationDeath(), grave, plugin)));
            }

            for (String string : plugin.getConfigManager().getConfigSection("obituary.lore", grave).getStringList("obituary.lore")) {
                loreList.add(MiniMessage.convertLegacyToMiniMessage(
                        StringUtil.parseString(string, grave.getLocationDeath(), grave, plugin)));
            }

            List<List<String>> pages = splitIntoPages(lineList, 13);

            int customModelData = plugin.getConfigManager().getConfigSection("obituary.model-data", grave)
                    .getInt("obituary.model-data", -1);
            CustomModelDataUtil.applyCustomModelData(bookMeta, customModelData);

            if (plugin.getConfigManager().getConfigSection("obituary.glow", grave).getBoolean("obituary.glow")) {
                bookMeta.addEnchant(durability, 1, true);
                // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                if (!plugin.getVersionManager().is_v1_7()) {
                    bookMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                }
            }

            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
            if (!plugin.getVersionManager().is_v1_7()
                    // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                    && !plugin.getVersionManager().is_v1_8()
                    // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                    && !plugin.getVersionManager().is_v1_9()) {
                bookMeta.setGeneration(null);
            }

            String title = plugin.getConfigManager().getConfigSection("obituary.title", grave).getString("obituary.title");
            String author = plugin.getConfigManager().getConfigSection("obituary.author", grave).getString("obituary.author");

            String titleOriginal = StringUtil.parseString(title, grave, plugin);
            String authorOriginal = StringUtil.parseString(author, grave, plugin);

            Component titleConverted = MiniMessage.convertLegacyToComponent(titleOriginal);
            Component authorConverted = MiniMessage.convertLegacyToComponent(authorOriginal);

            List<Component> componentPages = pages.stream()
                    .map(page -> MiniMessage.convertLegacyToComponent(String.join("\n", page)))
                    .collect(Collectors.toList());

            List<Component> componentLore = loreList.stream()
                    .map(MiniMessage::convertLegacyToComponent)
                    .collect(Collectors.toList());

            return MiniMessage.formatBookMeta(
                    plugin,
                    grave,
                    itemStack,
                    titleConverted,
                    authorConverted,
                    componentPages,
                    componentLore
            );
        } else {
            List<String> lineList = new ArrayList<>();
            List<String> loreList = new ArrayList<>();

            for (String lore : plugin.getConfigManager().getConfigSection("obituary.line", grave).getStringList("obituary.line")) {
                lineList.add(StringUtil.parseString(lore, grave.getLocationDeath(), grave, plugin));
            }

            for (String string : plugin.getConfigManager().getConfigSection("obituary.lore", grave).getStringList("obituary.lore")) {
                loreList.add(StringUtil.parseString(string, grave.getLocationDeath(), grave, plugin));
            }

            List<List<String>> pages = splitIntoPages(lineList, 13);

            int customModelData = plugin.getConfigManager().getConfigSection("obituary.model-data", grave)
                    .getInt("obituary.model-data", -1);
            CustomModelDataUtil.applyCustomModelData(bookMeta, customModelData);

            if (plugin.getConfigManager().getConfigSection("obituary.glow", grave).getBoolean("obituary.glow")) {
                bookMeta.addEnchant(durability, 1, true);
                // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                if (!plugin.getVersionManager().is_v1_7()) {
                    bookMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                }
            }

            // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
            if (!plugin.getVersionManager().is_v1_7()
                    // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                    && !plugin.getVersionManager().is_v1_8()
                    // TODO(2027.4.9.1): Remove pre-1.20 version checks and simplify this branch.
                    && !plugin.getVersionManager().is_v1_9()) {
                bookMeta.setGeneration(null);
            }

            List<String> stringPages = pages.stream()
                    .map(page -> String.join("\n", page))
                    .collect(Collectors.toList());

            bookMeta.setPages(stringPages);
            bookMeta.setLore(loreList);
            bookMeta.setTitle(ChatColor.WHITE + StringUtil.parseString(
                    plugin.getConfigManager().getConfigSection("obituary.title", grave).getString("obituary.title"), grave, plugin));
            bookMeta.setAuthor(StringUtil.parseString(
                    plugin.getConfigManager().getConfigSection("obituary.author", grave).getString("obituary.author"), grave, plugin));

            itemStack.setItemMeta(bookMeta);
            return itemStack;
        }
    }

    /**
     * Splits a list of strings into sublists, each containing up to maxLinesPerPage lines.
     *
     * @param lines           The list of strings to split.
     * @param maxLinesPerPage The maximum number of lines per page.
     * @return A list of pages, where each page is a list of strings.
     */
    private List<List<String>> splitIntoPages(List<String> lines, int maxLinesPerPage) {
        List<List<String>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += maxLinesPerPage) {
            pages.add(new ArrayList<>(lines.subList(i, Math.min(i + maxLinesPerPage, lines.size()))));
        }
        return pages;
    }

    /**
     * Creates an ItemStack representing the head of a grave owner.
     *
     * @param grave The grave to create a head for.
     * @return The created ItemStack.
     */
    public ItemStack getGraveHead(Grave grave) {
        ItemStack itemStack = plugin.getCompatibility().getSkullItemStack(grave, plugin);
        ItemMeta itemMeta = itemStack.getItemMeta();

        if (itemMeta == null) return itemStack;

        List<String> loreList = new ArrayList<>();

        for (String string : plugin.getConfigManager().getConfigSection("head.lore", grave).getStringList("head.lore")) {
            if (plugin.getIntegrationManager().hasMiniMessage()) {
                String loreNew = StringUtil.parseString("&7" + string, grave.getLocationDeath(), grave, plugin);
                loreList.add(MiniMessage.parseString(loreNew));
            } else {
                loreList.add(ChatColor.GRAY + StringUtil.parseString(string, grave.getLocationDeath(), grave, plugin));
            }
        }

        int customModelData = plugin.getConfigManager().getConfigSection("head.model-data", grave)
                .getInt("head.model-data", -1);
        CustomModelDataUtil.applyCustomModelData(itemMeta, customModelData);

        itemMeta.setLore(loreList);

        String displayName;
        if (plugin.getIntegrationManager().hasMiniMessage()) {
            String displayNameNew = StringUtil.parseString("&f" + plugin.getConfigManager().getConfigSection("head.name", grave)
                    .getString("head.name"), grave, plugin);
            displayName = MiniMessage.parseString(displayNameNew);
        } else {
            displayName = ChatColor.WHITE + StringUtil.parseString(
                    plugin.getConfigManager().getConfigSection("head.name", grave).getString("head.name"), grave, plugin);
        }

        itemMeta.setDisplayName(displayName);
        itemStack.setItemMeta(itemMeta);

        return itemStack;
    }

    /**
     * Creates an ItemStack representing a grave in a list.
     *
     * @param number The number to display on the item.
     * @param grave  The grave to create the ItemStack for.
     * @return The created ItemStack.
     */
    public ItemStack createGraveListItemStack(int number, Grave grave) {
        Enchantment durability = plugin.getVersionManager().getEnchantmentForVersion("DURABILITY");

        Material material;
        if (plugin.getConfigManager().getConfigSection("gui.menu.list.item.block", grave).getBoolean("gui.menu.list.item.block")) {
            String materialString = plugin.getConfigManager().getConfigSection("block.material", grave)
                    .getString("block.material", "CHEST");

            // TODO(2027.4.9.1): Remove the pre-1.20 capability fallback; keep modern API behavior.
            if ("PLAYER_HEAD".equals(materialString) && !plugin.getVersionManager().hasBlockData()) {
                materialString = "SKULL_ITEM";
            }

            material = Material.matchMaterial(materialString);
        } else {
            material = Material.matchMaterial(plugin.getConfigManager().getConfigSection("gui.menu.list.item.material", grave)
                    .getString("gui.menu.list.item.material", "CHEST"));
        }

        ItemStack itemStack = new ItemStack(material != null ? material : Material.CHEST);

        if ("PLAYER_HEAD".equals(itemStack.getType().name()) || "SKULL_ITEM".equals(itemStack.getType().name())) {
            itemStack = plugin.getCompatibility().getSkullItemStack(grave, plugin);
        }

        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) return itemStack;

        String name;
        if (plugin.getIntegrationManager().hasMiniMessage()) {
            String newName = StringUtil.parseString("&f" + plugin.getConfigManager().getConfigSection("gui.menu.list.name", grave)
                            .getString("gui.menu.list.name"),
                    grave, plugin).replace("%number%", String.valueOf(number));
            name = MiniMessage.parseString(newName);
        } else {
            name = ChatColor.WHITE + StringUtil.parseString(
                    plugin.getConfigManager().getConfigSection("gui.menu.list.name", grave).getString("gui.menu.list.name"),
                    grave, plugin).replace("%number%", String.valueOf(number));
        }

        List<String> loreList = new ArrayList<>();
        int customModelData = plugin.getConfigManager().getConfigSection("gui.menu.list.model-data", grave)
                .getInt("gui.menu.list.model-data", -1);

        for (String string : plugin.getConfigManager().getConfigSection("gui.menu.list.lore", grave).getStringList("gui.menu.list.lore")) {
            Entity ownerEntity = Bukkit.getEntity(grave.getOwnerUUID());
            if (plugin.getIntegrationManager().hasMiniMessage()) {
                String loreOriginal = StringUtil.parseString("&7" + string, ownerEntity,
                        grave.getLocationDeath(), grave, plugin);
                loreList.add(MiniMessage.parseString(loreOriginal));
            } else {
                loreList.add(ChatColor.GRAY + StringUtil.parseString(string, ownerEntity,
                        grave.getLocationDeath(), grave, plugin));
            }
        }

        if (plugin.getConfig().getBoolean("gui.menu.list.glow")) {
            itemMeta.addEnchant(durability, 1, true);
            itemMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }

        CustomModelDataUtil.applyCustomModelData(itemMeta, customModelData);

        itemMeta.setDisplayName(name);
        itemMeta.setLore(loreList);
        itemStack.setItemMeta(itemMeta);

        return itemStack;
    }

    /**
     * Creates the grave list item for a grave on another server of the proxy network.
     * Uses gui.menu.list.network.* with built-in defaults, so configs without that section still work.
     *
     * @param grave       The network grave.
     * @param viewer      The player viewing the list (for placeholders), may be null.
     * @param canTeleport Whether to add the click-to-teleport lore.
     * @return The created ItemStack.
     */
    public ItemStack createNetworkGraveListItemStack(NetworkGrave grave, Player viewer, boolean canTeleport) {
        String base = "gui.menu.list.network.";
        Material material = Material.matchMaterial(plugin.getConfig().getString(base + "material", "ENDER_PEARL"));
        ItemStack itemStack = new ItemStack(material != null ? material : Material.ENDER_PEARL);

        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) return itemStack;

        itemMeta.setDisplayName(formatNetworkLine("&f" + plugin.getConfig().getString(base + "name",
                "%owner_name%'s Grave &7(%server%)"), grave, viewer));

        List<String> lore = plugin.getConfig().isList(base + "lore")
                ? plugin.getConfig().getStringList(base + "lore")
                : List.of("Server: &f%server%", "Location: &f%world%, %x%x, %y%y, %z%z", "Created &f%age%");
        List<String> loreList = new ArrayList<>();
        for (String line : lore) {
            loreList.add(formatNetworkLine("&7" + line, grave, viewer));
        }

        if (canTeleport) {
            List<String> teleportLore = plugin.getConfig().isList(base + "teleport-lore")
                    ? plugin.getConfig().getStringList(base + "teleport-lore")
                    : List.of("", "&aClick to teleport");
            for (String line : teleportLore) {
                loreList.add(formatNetworkLine("&7" + line, grave, viewer));
            }
        }

        if (plugin.getConfig().getBoolean(base + "glow", false)) {
            itemMeta.addEnchant(plugin.getVersionManager().getEnchantmentForVersion("DURABILITY"), 1, true);
            itemMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }

        CustomModelDataUtil.applyCustomModelData(itemMeta, plugin.getConfig().getInt(base + "model-data", -1));

        itemMeta.setLore(loreList);
        itemStack.setItemMeta(itemMeta);

        return itemStack;
    }

    /**
     * Fills a network grave's placeholders into a line, then applies PlaceholderAPI, colour codes and MiniMessage.
     *
     * @param line the configured name or lore line
     * @param grave the grave on another server
     * @param viewer the player viewing the list, or null
     * @return the formatted line
     */
    private String formatNetworkLine(String line, NetworkGrave grave, Player viewer) {
        String replaced = line
                .replace("%grave_uuid%", grave.id().toString())
                .replace("%server%", grave.server())
                .replace("%world%", grave.world())
                .replace("%x%", String.valueOf(Math.round(grave.x())))
                .replace("%y%", String.valueOf(Math.round(grave.y())))
                .replace("%z%", String.valueOf(Math.round(grave.z())))
                .replace("%age%", ProxyBridge.age(plugin, viewer, System.currentTimeMillis() - grave.created()))
                .replace("%owner_name%", viewer != null ? viewer.getName() : "");

        String parsed = viewer != null ? StringUtil.parseString(replaced, viewer, plugin) : StringUtil.parseString(replaced, plugin);
        return plugin.getIntegrationManager().hasMiniMessage() ? MiniMessage.parseString(parsed) : parsed;
    }

    /**
     * Creates an ItemStack for a grave menu slot.
     *
     * @param slot  The slot number.
     * @param grave The grave to create the ItemStack for.
     * @return The created ItemStack.
     */
    public ItemStack createGraveMenuItemStack(int slot, Grave grave) {
        String materialString = plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".material", grave)
                .getString("gui.menu.grave.slot." + slot + ".material", "PAPER");
        Material material = Material.matchMaterial(materialString);
        Enchantment durability = plugin.getVersionManager().getEnchantmentForVersion("DURABILITY");

        if (material == null) {
            material = Material.PAPER;
            plugin.debugMessage(materialString.toUpperCase() + " is not a Material ENUM", 1);
        }

        ItemStack itemStack = new ItemStack(material);
        ItemMeta itemMeta = itemStack.getItemMeta();
        if (itemMeta == null) return itemStack;

        String name;
        if (plugin.getIntegrationManager().hasMiniMessage()) {
            String newName = StringUtil.parseString("&f" +
                    plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".name", grave)
                            .getString("gui.menu.grave.slot." + slot + ".name"), grave, plugin);
            name = MiniMessage.parseString(newName);
        } else {
            name = ChatColor.WHITE + StringUtil.parseString(
                    plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".name", grave)
                            .getString("gui.menu.grave.slot." + slot + ".name"), grave, plugin);
        }

        List<String> loreList = new ArrayList<>();
        int customModelData = plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".model-data", grave)
                .getInt("gui.menu.grave.slot." + slot + ".model-data", -1);

        for (String string : plugin.getConfigManager().getConfigSection("gui.menu.grave.slot." + slot + ".lore", grave)
                .getStringList("gui.menu.grave.slot." + slot + ".lore")) {
            Entity ownerEntity = Bukkit.getEntity(grave.getOwnerUUID());
            if (plugin.getIntegrationManager().hasMiniMessage()) {
                String newLore = StringUtil.parseString("&7" + string, ownerEntity,
                        grave.getLocationDeath(), grave, plugin);
                loreList.add(MiniMessage.parseString(newLore));
            } else {
                loreList.add(ChatColor.GRAY + StringUtil.parseString(string, ownerEntity,
                        grave.getLocationDeath(), grave, plugin));
            }
        }

        if (plugin.getConfig().getBoolean("gui.menu.grave.slot." + slot + ".glow")) {
            itemMeta.addEnchant(durability, 1, true);
            itemMeta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }

        CustomModelDataUtil.applyCustomModelData(itemMeta, customModelData);

        itemMeta.setDisplayName(name);
        itemMeta.setLore(loreList);
        itemStack.setItemMeta(itemMeta);

        return itemStack;
    }
}