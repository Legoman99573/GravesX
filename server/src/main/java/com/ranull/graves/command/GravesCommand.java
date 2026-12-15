package com.ranull.graves.command;

import com.ranull.graves.Graves;
import com.ranull.graves.data.EntityData;
import com.ranull.graves.data.HologramData;
import com.ranull.graves.util.StringUtil;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.type.Grave;
import dev.cwhead.GravesX.compatibility.CompatibilityTeleport;
import dev.cwhead.GravesX.util.PluginDownloadUtil;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Handles command execution and tab completion for the Graves plugin.
 */
public class GravesCommand implements CommandExecutor, TabCompleter {
    private final Graves plugin;
    private final Set<UUID> pendingImports = new HashSet<>();
    private final Set<UUID> pendingHologramMigrations = new HashSet<>();
    private boolean consolePendingImport = false;
    private boolean consolePendingHologramMigration = false;

    /**
     * Constructor to initialize the GravesCommand with the Graves plugin.
     *
     * @param plugin The Graves plugin instance.
     */
    public GravesCommand(Graves plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender commandSender, @NotNull Command command,
                             @NotNull String string, String[] args) {
        if (args.length < 1) {
            if (commandSender instanceof Player player) {
                if (plugin.getPermissionManager().hasGrantedPermission("graves.gui", player.getPlayer())) {
                    plugin.getGUIManager().openGraveList(player);
                } else {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player.getPlayer());
                }
            } else {
                sendHelpMenu(commandSender);
            }
        } else {
            switch (args[0].toLowerCase(Locale.ROOT)) {
                case "list", "gui" -> handleListGuiCommand(commandSender, args);
                case "teleport", "tp" -> handleTeleportCommand(commandSender, args);
                case "virtual", "open" -> handleVirtualCommand(commandSender, args);
                case "givetoken" -> handleGiveTokenCommand(commandSender, args);
                case "reload" -> handleReloadCommand(commandSender);
                case "dump" -> handleDumpCommand(commandSender);
                case "debug" -> handleDebugCommand(commandSender, args);
                case "cleanup" -> handleCleanupCommand(commandSender);
                case "purge" -> handlePurgeCommand(commandSender, args);
                case "import" -> handleImportCommand(commandSender, args);
                case "migration", "migrate" -> handleMigrationCommand(commandSender, args);
                case "addons", "addon" -> handleAddonCommand(commandSender, args);
                case "count" -> handleCountCommand(commandSender, args);
                case "network", "servers", "net" -> handleNetworkCommand(commandSender, args);
                case "help" -> sendHelpMenu(commandSender);
                default -> sendHelpMenu(commandSender);
            }
        }
        return true;
    }

    /**
     * Sends the help menu to the command sender.
     *
     * @param sender The command sender.
     */
    public void sendHelpMenu(CommandSender sender) {
        sender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RED + plugin.getName() + " " + ChatColor.DARK_GRAY + "v" + plugin.getVersion());

        if (sender instanceof Player player) {
            // GUI main command
            if (plugin.getPermissionManager().hasGrantedPermission("graves.gui", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Graves GUI");
            } else {
                sender.sendMessage(ChatColor.RED + "/graves " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Main Command");
            }

            // List / GUI (self)
            if (plugin.getPermissionManager().hasGrantedPermission("graves.gui", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves list " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Player graves");
            }

            // List / GUI (others)
            if (plugin.getPermissionManager().hasGrantedPermission("graves.gui.other", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves list {player} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " View player graves");
            }

            // Teleport (self)
            if (plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves teleport " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Teleport to your latest grave");
            }

            // Teleport (others)
            if (plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves teleport {player} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Teleport to latest player grave");
            }

            // Virtual / Open (self)
            if (plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves virtual " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Open your latest grave virtually");
            }

            // Virtual / Open (others)
            if (plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command.others", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves virtual {player} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Open latest player grave virtually");
            }

            // Give token
            if (plugin.getPermissionManager().hasGrantedPermission("graves.givetoken", player.getPlayer())) {
                if (plugin.getConfig().getBoolean("settings.token")) {
                    sender.sendMessage(ChatColor.RED + "/graves givetoken {player} {amount} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Give grave token");
                }
            }

            // Reload
            if (plugin.getPermissionManager().hasGrantedPermission("graves.reload", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves reload " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Reload plugin");
            }

            // Dump
            if (plugin.getPermissionManager().hasGrantedPermission("graves.dump", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves dump " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Dump server information");
            }

            // Debug
            if (plugin.getPermissionManager().hasGrantedPermission("graves.debug", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves debug {level} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Change debug level");
            }

            // Network (Velocity/BungeeCord)
            if (plugin.getProxyBridge() != null
                    && plugin.getPermissionManager().hasGrantedPermission("graves.network", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves network " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Grave counts per server");
                if (plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport", player.getPlayer())) {
                    sender.sendMessage(ChatColor.RED + "/graves network tp {server} {grave-uuid} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Teleport to a grave on another server");
                }
            }

            // Import
            if (plugin.getPermissionManager().hasGrantedPermission("graves.import", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves import {plugin} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Imports grave data from another grave plugin");
            }

            // Migration
            if (plugin.getPermissionManager().hasGrantedPermission("graves.migration", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves migration holograms " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Migrate ArmorStand holograms to TextDisplay holograms");
            }

            // Purge
            if (plugin.getPermissionManager().hasGrantedPermission("graves.purge", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves purge {type} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Purges based on type");
            }

            // Addon download
            if (plugin.getPermissionManager().hasGrantedPermission("graves.download.addons", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves addon {addon} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Downloads addon (Restart Required)");
            }

            // Cleanup
            if (plugin.getPermissionManager().hasGrantedPermission("graves.cleanup", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves cleanup " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Purges all graves");
            }

            // Count
            if (plugin.getPermissionManager().hasGrantedPermission("graves.count", player.getPlayer())) {
                sender.sendMessage(ChatColor.RED + "/graves count world {world} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Count graves in a world");
                sender.sendMessage(ChatColor.RED + "/graves count player {player} {world} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Count player graves in a world");
            }
        } else {
            sender.sendMessage(ChatColor.RED + "/graves " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Main Command");
            sender.sendMessage(ChatColor.RED + "/graves list {player} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " View player graves");
            sender.sendMessage(ChatColor.RED + "/graves teleport {player} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Teleport to latest grave");
            sender.sendMessage(ChatColor.RED + "/graves virtual {player} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Open latest grave virtually");
            if (plugin.getConfig().getBoolean("settings.token")) {
                sender.sendMessage(ChatColor.RED + "/graves givetoken {player} {amount} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Give grave token");
            }
            sender.sendMessage(ChatColor.RED + "/graves reload " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Reload plugin");
            sender.sendMessage(ChatColor.RED + "/graves dump " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Dump server information");
            sender.sendMessage(ChatColor.RED + "/graves debug {level} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Change debug level");
            sender.sendMessage(ChatColor.RED + "/graves import {plugin} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Imports grave data from another grave plugin");
            sender.sendMessage(ChatColor.RED + "/graves migration holograms " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Migrate ArmorStand holograms to TextDisplay holograms");
            sender.sendMessage(ChatColor.RED + "/graves purge {type} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Purges based on type");
            sender.sendMessage(ChatColor.RED + "/graves addon {addon} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Downloads addon (Restart Required)");
            sender.sendMessage(ChatColor.RED + "/graves cleanup " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Purges all graves");
            sender.sendMessage(ChatColor.RED + "/graves count world {world} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Count graves in a world");
            sender.sendMessage(ChatColor.RED + "/graves count player {player} {world} " + ChatColor.DARK_GRAY + "-" + ChatColor.RESET + " Count player graves in a world");
        }

        sender.sendMessage(ChatColor.DARK_GRAY + "Author: " + ChatColor.RED + "Ranull");
        sender.sendMessage(ChatColor.DARK_GRAY + "Maintainers: " + ChatColor.RED + "JaySmethers and Legoman99573");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender commandSender, @NotNull Command command,
                                      @NotNull String string, @NotNull String[] args) {
        List<String> stringList = new ArrayList<>();

        if (args.length == 1) {
            stringList.add("help");

            if (commandSender instanceof Player networkPlayer && plugin.getProxyBridge() != null
                    && plugin.getPermissionManager().hasGrantedPermission("graves.network", networkPlayer)) {
                stringList.add("network");
            }

            if (commandSender instanceof Player player
                    && plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command", player.getPlayer())) {
                stringList.add("teleport");
                stringList.add("tp");
                // offline teleport aliases share the same base permission
                stringList.add("tpoffline");
                stringList.add("teleportoffline");
            }

            if (commandSender instanceof Player player
                    && plugin.getPermissionManager().hasGrantedPermission("graves.import", player.getPlayer())) {
                stringList.add("import");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.migration", ((Player) commandSender).getPlayer())) {
                stringList.add("migration");
                stringList.add("migrate");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.gui", ((Player) commandSender).getPlayer())) {
                stringList.add("list");
                stringList.add("gui");
            }

            // virtual / open (alias) – self virtual access
            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command", ((Player) commandSender).getPlayer())) {
                stringList.add("virtual");
                stringList.add("open");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.reload", ((Player) commandSender).getPlayer())) {
                stringList.add("reload");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.dump", ((Player) commandSender).getPlayer())) {
                stringList.add("dump");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.debug", ((Player) commandSender).getPlayer())) {
                stringList.add("debug");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.cleanup", ((Player) commandSender).getPlayer())) {
                stringList.add("cleanup");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.purge", ((Player) commandSender).getPlayer())) {
                stringList.add("purge");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.download.addons", ((Player) commandSender).getPlayer())) {
                stringList.add("addon");
                stringList.add("addons");
            }

            if (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.count", ((Player) commandSender).getPlayer())) {
                stringList.add("count");
            }

            if (plugin.getRecipeManager() != null
                    && (!(commandSender instanceof Player)
                    || plugin.getPermissionManager().hasGrantedPermission("graves.givetoken", ((Player) commandSender).getPlayer()))) {
                stringList.add("givetoken");
            }
        } else if (args.length > 1) {
            String sub = args[0].toLowerCase(Locale.ROOT);

            switch (sub) {
                case "list":
                case "gui": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.gui.other", (Player) commandSender)) {

                        if (args.length == 2) {
                            String partialInput = args[1].trim().toLowerCase(Locale.ROOT);

                            if (partialInput.length() < 3) {
                                stringList.add("3 characters required");
                                break;
                            }

                            for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
                                if (!offlinePlayer.hasPlayedBefore() || offlinePlayer.getName() == null) {
                                    continue;
                                }

                                if (stringList.size() >= 25) {
                                    break;
                                }

                                String playerName = offlinePlayer.getName();
                                if (playerName.toLowerCase(Locale.ROOT).contains(partialInput)) {
                                    stringList.add(playerName);
                                }
                            }
                        }
                    }
                    break;
                }

                case "teleport":
                case "tp": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others", (Player) commandSender)) {
                        plugin.getServer().getOnlinePlayers().forEach(player -> stringList.add(player.getName()));
                    }
                    break;
                }

                case "tpoffline":
                case "teleportoffline": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others", (Player) commandSender)) {

                        if (args.length == 2) {
                            String partialInput = args[1].trim().toLowerCase(Locale.ROOT);

                            if (partialInput.length() < 3) {
                                stringList.add("3 characters required");
                                break;
                            }

                            for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
                                if (!offlinePlayer.hasPlayedBefore() || offlinePlayer.getName() == null) {
                                    continue;
                                }

                                if (stringList.size() >= 25) {
                                    break;
                                }

                                String playerName = offlinePlayer.getName();
                                if (playerName.toLowerCase(Locale.ROOT).contains(partialInput)) {
                                    stringList.add(playerName);
                                }
                            }
                        }
                    }
                    break;
                }

                case "virtual":
                case "open": {
                    if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command.others", (Player) commandSender)) {
                        if (args.length == 2) {
                            String partialInput = args[1].trim().toLowerCase(Locale.ROOT);

                            if (partialInput.length() < 3) {
                                stringList.add("3 characters required");
                                break;
                            }

                            for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
                                if (!offlinePlayer.hasPlayedBefore() || offlinePlayer.getName() == null) {
                                    continue;
                                }

                                if (stringList.size() >= 25) {
                                    break;
                                }

                                String playerName = offlinePlayer.getName();
                                if (playerName.toLowerCase(Locale.ROOT).contains(partialInput)) {
                                    stringList.add(playerName);
                                }
                            }
                        }
                    }
                    break;
                }

                case "debug": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.debug", ((Player) commandSender).getPlayer())) {
                        stringList.add("0");
                        stringList.add("1");
                        stringList.add("2");
                    }
                    break;
                }

                case "import": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.import", ((Player) commandSender).getPlayer())) {
                        stringList.add("AngelChest");
                        stringList.add("angelchest");
                        stringList.add("confirm");
                    }
                    break;
                }

                case "migration":
                case "migrate": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.migration", ((Player) commandSender).getPlayer())) {
                        if (args.length == 2) {
                            stringList.add("holograms");
                            stringList.add("hologram");
                        } else if (args.length == 3
                                && (args[1].equalsIgnoreCase("holograms") || args[1].equalsIgnoreCase("hologram"))) {
                            stringList.add("confirm");
                        }
                    }
                    break;
                }

                case "addon":
                case "addons": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.download.addon", ((Player) commandSender).getPlayer())) {
                        stringList.add("LandProtection");
                    }
                    break;
                }

                case "purge": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.debug", ((Player) commandSender).getPlayer())) {

                        if (args.length == 2) {
                            stringList.add("graves");
                            stringList.add("grave");
                            stringList.add("player");
                            stringList.add("offline-player");
                            stringList.add("holograms");
                            stringList.add("hologram");
                            stringList.add("grave-specific");
                            stringList.add("grave-uuid");
                            stringList.add("abandon");
                            stringList.add("abandoned");
                        }

                        if ((args.length == 3 && args[1].equals("offline-player"))
                                || (args.length == 3 && args[1].equals("player"))) {
                            String partialInput = args[2].trim().toLowerCase(Locale.ROOT);

                            if (partialInput.length() < 3) {
                                stringList.add("<3 characters required>");
                                break;
                            }

                            for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
                                if (!offlinePlayer.hasPlayedBefore() || offlinePlayer.getName() == null) {
                                    continue;
                                }

                                if (stringList.size() >= 25) {
                                    break;
                                }

                                String playerName = offlinePlayer.getName();
                                if (playerName.toLowerCase(Locale.ROOT).contains(partialInput)) {
                                    stringList.add(playerName);
                                }
                            }
                        }

                        if ((args.length == 3 && args[1].equals("grave-specific"))
                                || (args.length == 3 && args[1].equals("grave-uuid"))) {
                            String partialInput = args[2];
                            List<Grave> graveList = new ArrayList<>(plugin.getCacheManager().getGraveMap().values());

                            for (Grave grave : graveList) {
                                String uuid = grave.getUUID().toString();
                                if (uuid.startsWith(partialInput)) {
                                    stringList.add(grave.getUUID().toString());
                                }
                            }
                        }
                    }
                    break;
                }

                case "givetoken": {
                    if (plugin.getRecipeManager() != null
                            && (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.givetoken", ((Player) commandSender).getPlayer()))) {

                        if (args.length == 2) {
                            plugin.getServer().getOnlinePlayers().forEach(player -> stringList.add(player.getName()));
                        } else if (args.length == 3) {
                            stringList.addAll(plugin.getRecipeManager().getTokenList());
                        }
                    }
                    break;
                }

                case "network":
                case "servers":
                case "net": {
                    if (plugin.getProxyBridge() != null) {
                        stringList.addAll(plugin.getProxyBridge().tabComplete(commandSender, args));
                    }
                    break;
                }

                case "count": {
                    if (!(commandSender instanceof Player)
                            || plugin.getPermissionManager().hasGrantedPermission("graves.count", ((Player) commandSender).getPlayer())) {

                        if (args.length == 2) {
                            stringList.add("world");
                            stringList.add("player");
                        } else if (args.length == 3) {
                            if (args[1].equalsIgnoreCase("world")) {
                                String partialInput = args[2].toLowerCase(Locale.ROOT);
                                for (World world : Bukkit.getWorlds()) {
                                    String worldName = world.getName();
                                    if (worldName.toLowerCase(Locale.ROOT).startsWith(partialInput)) {
                                        stringList.add(worldName);
                                    }
                                }
                            } else if (args[1].equalsIgnoreCase("player")) {
                                String partialInput = args[2].trim().toLowerCase(Locale.ROOT);

                                if (partialInput.length() < 3) {
                                    stringList.add("<3 characters required>");
                                    break;
                                }

                                for (OfflinePlayer offlinePlayer : Bukkit.getOfflinePlayers()) {
                                    if (!offlinePlayer.hasPlayedBefore() || offlinePlayer.getName() == null) {
                                        continue;
                                    }

                                    if (stringList.size() >= 25) {
                                        break;
                                    }

                                    String playerName = offlinePlayer.getName();
                                    if (playerName.toLowerCase(Locale.ROOT).contains(partialInput)) {
                                        stringList.add(playerName);
                                    }
                                }
                            }
                        } else if (args.length == 4 && args[1].equalsIgnoreCase("player")) {
                            String partialInput = args[3].toLowerCase(Locale.ROOT);
                            for (World world : Bukkit.getWorlds()) {
                                String worldName = world.getName();
                                if (worldName.toLowerCase(Locale.ROOT).startsWith(partialInput)) {
                                    stringList.add(worldName);
                                }
                            }
                        }
                    }
                    break;
                }

                default:
                    break;
            }
        }

        return stringList;
    }

    /**
     *  Sends an owner-specific, localized message with the normal formatting pipeline.
     */
    private void sendLocalizedNoGraves(Player viewer, String key, String ownerName) {
        String message = plugin.getLanguageManager().get(viewer, key);

        if (message == null || message.isEmpty())
            return;
        String prefix = plugin.getLanguageManager().get(viewer, "message.prefix");
        String combined = (prefix == null ? "" : prefix) + message.replace("%owner_name%", ownerName);
        String formatted = StringUtil.parseString(combined, viewer, plugin);

        if (plugin.getIntegrationManager().hasMiniMessage()) {
            MiniMessage.sendMessage(viewer, formatted);
        } else {
            viewer.sendMessage(formatted);
        }
    }

    private void handleListGuiCommand(CommandSender commandSender, String[] args) {
        if (commandSender instanceof Player player) {

            if (args.length == 1) {
                if (plugin.getPermissionManager().hasGrantedPermission("graves.gui", player.getPlayer())) {
                    plugin.getGUIManager().openGraveList(player);
                } else {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player.getPlayer());
                }
            } else if (args.length == 2) {
                if (plugin.getPermissionManager().hasGrantedPermission("graves.gui.other", player.getPlayer())) {
                    OfflinePlayer otherPlayer = plugin.getServer().getOfflinePlayer(args[1]);

                    if (!plugin.getGraveManager().getGraveList(otherPlayer).isEmpty()) {
                        plugin.getGUIManager().openGraveList(player, otherPlayer.getUniqueId());
                    } else {
                        sendLocalizedNoGraves(player, "message.empty-other", args[1]);
                    }
                } else {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player);
                }
            }
        } else {
            sendHelpMenu(commandSender);
        }
    }

    private void handleAddonCommand(CommandSender commandSender, String[] args) {
        if (args.length == 2) {
            if (commandSender instanceof Player player && plugin.getPermissionManager().hasGrantedPermission("graves.download.addons", player.getPlayer())) {
                switch (args[1].toUpperCase(Locale.ROOT)) {
                    case "LANDPROTECTION":
                        try {
                            PluginDownloadUtil.downloadAndReplacePlugin(120633, "GravesXAddon-LandProtection", "plugins", commandSender);
                        } catch (IOException e) {
                            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "An error occurred while running command. Check console.");
                            plugin.getLogger().warning("An issue occurred while running this command.");
                            plugin.logStackTrace(e);
                        }
                        break;
                    default:
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "Must enter a valid addon.");
                }
            } else {
                if (commandSender instanceof Player player) {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player.getPlayer());
                }
            }
        } else {
            sendHelpMenu(commandSender);
        }
    }

    private void handleVirtualCommand(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player player)) {
            sendHelpMenu(commandSender);
            return;
        }

        if (args.length == 1 || (args.length == 2 && args[1].equalsIgnoreCase(player.getName()))) {
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }

            var graves = plugin.getGraveManager().getGraveList(player);

            if (graves == null || graves.isEmpty()) {
                plugin.getEntityManager().sendMessage("message.empty", player);
                return;
            }

            Grave grave = graves.get(0);

            if (grave == null) {
                plugin.getEntityManager().sendMessage("message.empty", player);
                return;
            }

            Location deathLoc = grave.getLocationDeath();
            if (deathLoc == null || deathLoc.getWorld() == null) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                        + ChatColor.RESET + "Grave location is unavailable.");
                return;
            }

            plugin.getGraveManager().openGrave(player, grave.getLocationDeath(), grave);
            return;
        }

        if (args.length == 2 && !args[1].equalsIgnoreCase(player.getName())) {
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command.others", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }

            OfflinePlayer targetPl = plugin.getServer().getOfflinePlayer(args[1]);
            var graves = plugin.getGraveManager().getGraveList(targetPl);

            if (graves == null || graves.isEmpty()) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                        + ChatColor.RESET + ChatColor.RED + args[1] + ChatColor.RESET + " has no graves.");
                return;
            }

            Grave grave = graves.get(0);

            if (grave == null) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                        + ChatColor.RESET + ChatColor.RED + args[1] + ChatColor.RESET + " has no graves.");
                return;
            }

            Location base = grave.getLocationDeath();
            if (base == null || base.getWorld() == null) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                        + ChatColor.RESET + "Grave location is unavailable.");
                return;
            }

            plugin.getGraveManager().openGrave(player, grave.getLocationDeath(), grave);
            return;
        }

        sendHelpMenu(commandSender);
    }

    private void handleTeleportCommand(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player player)) {
            sendHelpMenu(commandSender);
            return;
        }

        if (args.length == 1 || (args.length == 2 && args[1].equalsIgnoreCase(player.getName()))) {
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }

            var graves = plugin.getGraveManager().getGraveList(player);
            if (graves.isEmpty()) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "You have no graves.");
                return;
            }

            Grave grave = graves.get(0);
            Location deathLoc = grave.getLocationDeath();
            if (deathLoc == null || deathLoc.getWorld() == null) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "Grave location is unavailable.");
                return;
            }

            if (plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.free", player)) {
                CompatibilityTeleport.teleportSafely(player, deathLoc, plugin).thenAccept(ok -> {
                    if (!ok) {
                        player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "Teleport failed.");
                    }
                });
            } else {
                Location target = plugin.getGraveManager()
                        .getGraveLocationList(player.getLocation(), grave)
                        .get(0);
                plugin.getEntityManager().teleportEntity(player, target, grave);
            }
            return;
        }

        if (args.length == 2 && !args[1].equalsIgnoreCase(player.getName())) {
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }

            OfflinePlayer targetPl = plugin.getServer().getOfflinePlayer(args[1]);
            var graves = plugin.getGraveManager().getGraveList(targetPl);
            if (graves.isEmpty()) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + ChatColor.RED + args[1] + ChatColor.RESET + " has no graves.");
                return;
            }

            Grave grave = graves.get(0);
            Location base = grave.getLocationDeath();
            if (base == null || base.getWorld() == null) {
                player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "Grave location is unavailable.");
                return;
            }

            if (plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others.free", player)) {
                // Resolve a safe spot near the grave (+1,0,+1) using your helper
                Location target = plugin.getGraveManager().getGraveLocation(base.clone().add(1, 0, 1), grave);
                CompatibilityTeleport.teleportSafely(player, target, plugin).thenAccept(ok -> {
                    if (!ok) {
                        player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET + "Teleport failed.");
                    }
                });
            } else {
                Location target = plugin.getGraveManager()
                        .getGraveLocationList(player.getLocation(), grave)
                        .get(0);
                plugin.getEntityManager().teleportEntity(player, target, grave);
            }
            return;
        }

        // Otherwise show help
        sendHelpMenu(commandSender);
    }

    private void handleNetworkCommand(CommandSender commandSender, String[] args) {
        if (plugin.getProxyBridge() == null) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Proxy support is disabled in the GravesX config.");
            return;
        }

        plugin.getProxyBridge().handleCommand(commandSender, args);
    }

    private void handleGiveTokenCommand(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.givetoken", ((Player) commandSender).getPlayer())) {
            if (args.length == 1) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + ChatColor.RESET + "/graves givetoken {player} {token}");
            } else if (args.length == 2) {
                if (commandSender instanceof Player player) {
                    ItemStack itemStack = plugin.getRecipeManager().getToken(args[1].toLowerCase(Locale.ROOT));

                    if (itemStack != null) {
                        plugin.getEntityManager().sendMessage("message.give-token", player);
                        player.getInventory().addItem(itemStack);
                    } else {
                        player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Token " + args[1] + " not found.");
                    }
                } else {
                    commandSender.sendMessage("Only players can run this command, " +
                            "try /graves givetoken {name} {token}");
                }
            } else if (args.length == 3) {
                Player player = plugin.getServer().getPlayer(args[1]);

                if (player != null) {
                    ItemStack itemStack = plugin.getRecipeManager().getToken(args[2].toLowerCase(Locale.ROOT));

                    if (itemStack != null) {
                        plugin.getEntityManager().sendMessage("message.give-token", player);
                        player.getInventory().addItem(itemStack);
                    } else {
                        player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Token " + args[2] + " not found.");
                    }
                } else {
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + "Player " + args[1] + " not found.");
                }
            } else if (args.length == 4) {
                Player player = plugin.getServer().getPlayer(args[1]);

                if (player != null) {
                    ItemStack itemStack = plugin.getRecipeManager().getToken(args[2].toLowerCase(Locale.ROOT));

                    if (itemStack != null) {
                        try {
                            int amount = Integer.parseInt(args[3]);
                            int count = 0;

                            while (count < amount) {
                                player.getInventory().addItem(itemStack);
                                count++;
                            }
                        } catch (NumberFormatException ignored) {
                            player.getInventory().addItem(itemStack);
                        }

                        plugin.getEntityManager().sendMessage("message.give-token", player);
                    } else {
                        player.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Token " + args[2] + " not found.");
                    }
                } else {
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + "Player " + args[1] + " not found.");
                }
            }
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }

    private void handleReloadCommand(CommandSender commandSender) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.reload", ((Player) commandSender).getPlayer())) {

            Plugin skriptPlugin = plugin.getServer().getPluginManager().getPlugin("Skript");
            if (skriptPlugin != null && skriptPlugin.isEnabled()) {
                plugin.getLogger().warning("Skript v." + skriptPlugin.getDescription().getVersion() + " detected. Skript Integration option will only take effect on restart.");
            }

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Reloading " + plugin.getName() + "...");

            final long start = System.nanoTime();
            plugin.reloadAsync().whenComplete((unused, error) -> {
                Runnable notifySender = () -> {
                    if (error != null) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Reload failed or could not start. Check the server log for details.");
                        return;
                    }
                    final long tookMs = (System.nanoTime() - start) / 1_000_000L;
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + plugin.getName() + " reloaded. " + ChatColor.DARK_GRAY + "(" + tookMs + "ms)");
                };
                if (commandSender instanceof Player player) {
                    plugin.getSchedulerManager().execute(player, notifySender);
                } else {
                    plugin.getSchedulerManager().runTask(notifySender);
                }
            });
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }

    private void handleDumpCommand(CommandSender commandSender) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.dump", ((Player) commandSender).getPlayer())) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Running dump functions...");
            plugin.dumpServerInfo(commandSender);
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }

    private void handleDebugCommand(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.debug", ((Player) commandSender).getPlayer())) {
            if (args.length > 1) {
                try {
                    plugin.getConfig().set("settings.debug.level", Integer.parseInt(args[1]));

                    if (commandSender instanceof Player player) {
                        List<String> stringList = plugin.getConfig().getStringList("settings.debug.user");

                        stringList.add(player.getUniqueId().toString());
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + ChatColor.RESET + "Debug level changed to: (" + args[1]
                                + "), User (" + player.getName() + ") added, This won't persist "
                                + "across restarts or reloads.");
                    } else {
                        plugin.getLogger().info("Debug level changed to: (" + args[1]
                                + "), This won't persist across restarts or reloads.");
                    }
                } catch (NumberFormatException ignored) {
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + ChatColor.RESET + args[1] + " is not a valid int.");
                }
            } else {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + ChatColor.RESET + "/graves debug {level}");
            }
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }

    private void handleCleanupCommand(CommandSender commandSender) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.cleanup", ((Player) commandSender).getPlayer())) {
            List<Grave> graveList = new ArrayList<>(plugin.getCacheManager().getGraveMap().values());

            for (Grave grave : graveList) {
                plugin.getGraveManager().removeGrave(grave);
            }

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                    + ChatColor.RESET + graveList.size() + " graves cleaned up.");
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }

    private void handlePurgeCommand(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.purge", ((Player) commandSender).getPlayer())) {
            if (args.length < 2) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "Please specify a subcommand.");
                return;
            }

            String subcommand = args[1].toLowerCase(Locale.ROOT);
            switch (subcommand) {
                case "holograms", "hologram" -> {
                    int count = 0;
                    for (World world : plugin.getServer().getWorlds()) {
                        for (Entity entity : world.getEntities()) {
                            if (entity.getScoreboardTags().contains("graveHologram")) {
                                entity.remove();
                                count++;
                            }
                        }
                    }
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                            + ChatColor.RESET + count + " holograms purged.");
                }
                case "player", "offline-player" -> {
                    if (args.length < 3) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Please specify an offline player's name.");
                        return;
                    }

                    String targetOfflinePlayerName = args[2];
                    OfflinePlayer targetOfflinePlayer = Bukkit.getOfflinePlayer(targetOfflinePlayerName);

                    if (!targetOfflinePlayer.hasPlayedBefore()) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Player not found or has never played on this server.");
                        return;
                    }

                    UUID offlinePlayerUUID = targetOfflinePlayer.getUniqueId();
                    boolean offlineGraveFound = false;

                    for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                        if (grave.getOwnerUUID().equals(offlinePlayerUUID)) {
                            plugin.getGraveManager().removeGrave(grave);
                            offlineGraveFound = true;
                        }
                    }

                    if (offlineGraveFound) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Graves of offline player " + targetOfflinePlayerName + " purged.");
                    } else {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "No graves found for offline player " + targetOfflinePlayerName + ".");
                    }
                }
                case "grave-specific", "grave-uuid" -> {
                    if (args.length < 3) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Please specify a grave UUID.");
                        return;
                    }

                    final UUID graveUUIDTarget;
                    try {
                        graveUUIDTarget = UUID.fromString(args[2]);
                    } catch (IllegalArgumentException e) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Invalid UUID format.");
                        return;
                    }

                    Grave target = null;
                    for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                        if (graveUUIDTarget.equals(grave.getUUID())) {
                            target = grave;
                            break;
                        }
                    }

                    if (target == null) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "No graves found for UUID " + args[2] + ".");
                        return;
                    }

                    final Grave grave = target;

                    // Purge must be performed on the main/region-safe thread (no blocking)
                    plugin.getSchedulerManager().runTask(() -> {
                        plugin.getGraveManager().removeGrave(grave);

                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Grave UUID " + graveUUIDTarget + " purged.");
                    });
                }
                case "abandon", "abandoned" -> {
                    int purged = 0;
                    List<Grave> gravesToPurge = new ArrayList<>();

                    for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                        if (plugin.getGraveManager().isGraveAbandoned(grave)) {
                            gravesToPurge.add(grave);
                        }
                    }

                    for (Grave grave : gravesToPurge) {
                        plugin.getGraveManager().removeGrave(grave);
                        purged++;
                    }

                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " +
                            ChatColor.RESET + purged + " abandoned grave(s) purged.");
                }
                default -> {
                    List<Grave> allGraves = new ArrayList<>(plugin.getCacheManager().getGraveMap().values());
                    for (Grave grave : allGraves) {
                        plugin.getGraveManager().removeGrave(grave);
                    }
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + allGraves.size() + " graves purged.");
                }
            }
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }

    private void handleImportCommand(CommandSender commandSender, String[] args) {
        if (args == null || args.length == 0) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Usage: /graves import {plugin}");
            return;
        }

        String sub = args[1].toLowerCase(Locale.ROOT);

        boolean isConsole = !(commandSender instanceof Player);
        Player player = isConsole ? null : (Player) commandSender;

        if (!isConsole) {
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.import", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }
        }

        if (sub.equals("angelchest")) {
            if (isConsole) {
                consolePendingImport = true;
            } else {
                pendingImports.add(player.getUniqueId());
            }

            plugin.debugMessage(plugin.getImportManager().countAngelChestStatusText(), 1);
            plugin.debugMessage(plugin.getImportManager().listAngelChestMissingWorldText(), 2);

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET +
                    "This will import " + ChatColor.RED + plugin.getImportManager().countAngelChestImportableOnly() + ChatColor.RESET + " graves from AngelChest. This may create many graves and cannot be undone.\n" +
                    "You bear in mind that hex color codes may not convert over.\n" +
                    ChatColor.YELLOW + "Type " + ChatColor.RED + "/graves import confirm" + ChatColor.YELLOW + " to proceed.");
            return;
        }

        if (sub.equals("confirm")) {
            boolean allowed = isConsole ? consolePendingImport : pendingImports.remove(player.getUniqueId());

            if (!allowed) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET +
                        "No pending import request. Run /graves import {plugin} first.");
                return;
            }

            if (isConsole) {
                consolePendingImport = false;
            }

            List<Grave> graveList = plugin.getImportManager().importExternalPluginAngelChest();

            int placed = 0;
            for (Grave grave : graveList) {
                plugin.getDataManager().addGrave(grave);
                if (grave.getLocationDeath() != null) {
                    plugin.getGraveManager().placeGrave(grave.getLocationDeath(), grave);
                    placed++;
                }
            }

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET +
                    "Imported " + graveList.size() + " graves from AngelChest"
                    + (placed != graveList.size()
                    ? (" (" + placed + " placed, " + (graveList.size() - placed) + " skipped due to missing location)")
                    : "")
                    + ".");
            return;
        }

        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                + "Usage: /graves import {plugin}");
    }

    private void handleMigrationCommand(CommandSender commandSender, String[] args) {
        boolean isConsole = !(commandSender instanceof Player);
        Player player = isConsole ? null : (Player) commandSender;

        if (!isConsole && !plugin.getPermissionManager().hasGrantedPermission("graves.migration", player)) {
            plugin.getEntityManager().sendMessage("message.permission-denied", player);
            return;
        }

        if (args.length < 2) {
            sendMigrationList(commandSender);
            return;
        }

        if (!args[1].equalsIgnoreCase("holograms") && !args[1].equalsIgnoreCase("hologram")) {
            sendMigrationList(commandSender);
            return;
        }

        if (!plugin.getVersionManager().isHasTextDisplays()) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "TextDisplay holograms are not supported on this server version.");
            return;
        }

        if (args.length >= 3 && args[2].equalsIgnoreCase("confirm")) {
            boolean allowed = isConsole ? consolePendingHologramMigration : pendingHologramMigrations.remove(player.getUniqueId());

            if (!allowed) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "No pending hologram migration request. Run /graves migration holograms first.");
                return;
            }

            if (isConsole) {
                consolePendingHologramMigration = false;
            }

            int migrated = migrateArmorStandHologramsToTextDisplays();

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Hologram migration complete. Graves migrated to the modern TextDisplay system: "
                    + ChatColor.RED + migrated + ChatColor.RESET + ".");
            return;
        }

        if (args.length > 2) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Usage: /graves migration holograms confirm");
            return;
        }

        Set<UUID> graveUUIDs = getArmorStandHologramGraveUUIDs();
        if (graveUUIDs.isEmpty()) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "No ArmorStand grave holograms were found to migrate.");
            return;
        }

        if (isConsole) {
            consolePendingHologramMigration = true;
        } else {
            pendingHologramMigrations.add(player.getUniqueId());
        }

        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                + "This will migrate all ArmorStand grave holograms for " + ChatColor.RED + graveUUIDs.size() + ChatColor.RESET
                + " graves to TextDisplay holograms. This may take time.\n"
                + ChatColor.YELLOW + "Type " + ChatColor.RED + "/graves migration holograms confirm"
                + ChatColor.YELLOW + " to proceed.");
    }

    private int migrateArmorStandHologramsToTextDisplays() {
        Set<UUID> graveUUIDs = getArmorStandHologramGraveUUIDs();
        int migrated = 0;

        for (UUID graveUUID : graveUUIDs) {
            Grave grave = plugin.getCacheManager().getGraveMap().get(graveUUID);
            if (grave == null || grave.getLocationDeath() == null || grave.getLocationDeath().getWorld() == null) {
                continue;
            }

            boolean hasTextDisplay = hasHologramBackend(graveUUID, HologramData.Backend.TEXT_DISPLAY);

            plugin.getArmorStandManager().removeHologram(grave);
            plugin.getArmorStandManager().purgeWorldArmorStandHolograms(grave);
            if (!hasTextDisplay) {
                plugin.getTextDisplayManager().createHologram(grave.getLocationDeath(), grave);
            }

            migrated++;
        }

        return migrated;
    }

    private void sendMigrationList(CommandSender commandSender) {
        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                + "Available migrations:");
        commandSender.sendMessage(ChatColor.RED + "/graves migration holograms " + ChatColor.DARK_GRAY + "-"
                + ChatColor.RESET + " Migrate ArmorStand grave holograms to TextDisplay holograms");
    }

    private Set<UUID> getArmorStandHologramGraveUUIDs() {
        Set<UUID> graveUUIDs = new HashSet<>();

        for (EntityData entityData : new ArrayList<>(plugin.getCacheManager().getEntityMap().values())) {
            if (!(entityData instanceof HologramData hologramData)) {
                continue;
            }

            if (hologramData.getBackend() != HologramData.Backend.ARMOR_STAND) {
                continue;
            }

            UUID graveUUID = hologramData.getUUIDGrave();
            if (graveUUID != null && plugin.getCacheManager().getGraveMap().containsKey(graveUUID)) {
                graveUUIDs.add(graveUUID);
            }
        }

        return graveUUIDs;
    }

    private boolean hasHologramBackend(UUID graveUUID, HologramData.Backend backend) {
        if (graveUUID == null || backend == null) {
            return false;
        }

        for (EntityData entityData : new ArrayList<>(plugin.getCacheManager().getEntityMap().values())) {
            if (entityData instanceof HologramData hologramData
                    && graveUUID.equals(hologramData.getUUIDGrave())
                    && hologramData.getBackend() == backend) {
                return true;
            }
        }

        return false;
    }

    private void handleCountCommand(CommandSender commandSender, String[] args) {
        if (commandSender instanceof Player player
                && !plugin.getPermissionManager().hasGrantedPermission("graves.count", player.getPlayer())) {
            plugin.getEntityManager().sendMessage("message.permission-denied", player);
            return;
        }

        if (args.length < 2) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Usage: /graves count world [world]");
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Usage: /graves count player <player> [world]");
            return;
        }

        String type = args[1].toLowerCase(Locale.ROOT);

        switch (type) {
            case "world" -> {
                World targetWorld;

                if (args.length >= 3) {
                    targetWorld = Bukkit.getWorld(args[2]);
                    if (targetWorld == null) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "World " + ChatColor.RED + args[2] + ChatColor.RESET + " not found.");
                        return;
                    }
                } else {
                    if (!(commandSender instanceof Player player)) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Console must specify a world.");
                        return;
                    }
                    targetWorld = player.getWorld();
                }

                int count = 0;
                for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                    Location location = grave.getLocationDeath();
                    if (location != null && location.getWorld() != null
                            && location.getWorld().getUID().equals(targetWorld.getUID())) {
                        count++;
                    }
                }

                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "Found " + ChatColor.RED + count + ChatColor.RESET + " grave(s) in world "
                        + ChatColor.RED + targetWorld.getName() + ChatColor.RESET + ".");
            }

            case "player" -> {
                OfflinePlayer targetPlayer;
                World targetWorld;

                if (args.length == 2) {
                    if (!(commandSender instanceof Player player)) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Console must specify a player and world.");
                        return;
                    }

                    targetPlayer = player;
                    targetWorld = player.getWorld();
                } else if (args.length == 3) {
                    if (!(commandSender instanceof Player player)) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Console must specify a world.");
                        return;
                    }

                    targetPlayer = Bukkit.getOfflinePlayer(args[2]);
                    if (targetPlayer.getName() == null && !targetPlayer.hasPlayedBefore()) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Player not found or has never played on this server.");
                        return;
                    }

                    targetWorld = player.getWorld();
                } else {
                    targetPlayer = Bukkit.getOfflinePlayer(args[2]);
                    if (targetPlayer.getName() == null && !targetPlayer.hasPlayedBefore()) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Player not found or has never played on this server.");
                        return;
                    }

                    targetWorld = Bukkit.getWorld(args[3]);
                    if (targetWorld == null) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "World " + ChatColor.RED + args[3] + ChatColor.RESET + " not found.");
                        return;
                    }
                }

                int count = 0;
                UUID targetUUID = targetPlayer.getUniqueId();

                for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                    if (!targetUUID.equals(grave.getOwnerUUID())) {
                        continue;
                    }

                    Location location = grave.getLocationDeath();
                    if (location != null && location.getWorld() != null && location.getWorld().getUID().equals(targetWorld.getUID())) {
                        count++;
                    }
                }

                String playerName = targetPlayer.getName() != null ? targetPlayer.getName() : targetUUID.toString();

                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "Found " + ChatColor.RED + count + ChatColor.RESET + " grave(s) for "
                        + ChatColor.RED + playerName + ChatColor.RESET + " in world "
                        + ChatColor.RED + targetWorld.getName() + ChatColor.RESET + ".");
            }

            default -> {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "Usage: /graves count world [world]");
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "Usage: /graves count player [player] [world]");
            }
        }
    }
}
