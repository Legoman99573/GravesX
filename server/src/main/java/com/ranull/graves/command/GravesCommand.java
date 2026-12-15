package com.ranull.graves.command;

import com.ranull.graves.Graves;
import dev.cwhead.GravesX.command.subcommands.*;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Handles command execution for the Graves plugin by dispatching to the registered
 * {@link GravesSubCommand}s.
 */
public class GravesCommand implements CommandExecutor {
    private final Graves plugin;
    private final Map<String, GravesSubCommand> subCommands = new HashMap<>();

    /**
     * Constructor to initialize the GravesCommand with the Graves plugin.
     *
     * @param plugin The Graves plugin instance.
     */
    public GravesCommand(Graves plugin) {
        this.plugin = plugin;

        register(new ListSubCommand(plugin, this));
        register(new TeleportSubCommand(plugin, this));
        register(new VirtualSubCommand(plugin, this));
        register(new GiveTokenSubCommand(plugin, this));
        register(new ReloadSubCommand(plugin, this));
        register(new DumpSubCommand(plugin, this));
        register(new DebugSubCommand(plugin, this));
        register(new CleanupSubCommand(plugin, this));
        register(new PurgeSubCommand(plugin, this));
        register(new ImportSubCommand(plugin, this));
        register(new MigrationSubCommand(plugin, this));
        register(new AddonSubCommand(plugin, this));
        register(new CountSubCommand(plugin, this));
        register(new NetworkSubCommand(plugin, this));
    }

    /**
     * Registers a subcommand under its name and all of its aliases.
     *
     * @param subCommand The subcommand to register.
     */
    public void register(GravesSubCommand subCommand) {
        for (String alias : subCommand.getAliases()) {
            subCommands.put(alias.toLowerCase(Locale.ROOT), subCommand);
        }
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
            return true;
        }

        GravesSubCommand subCommand = subCommands.get(args[0].toLowerCase(Locale.ROOT));
        if (subCommand != null) {
            subCommand.execute(commandSender, args);
        } else {
            sendHelpMenu(commandSender);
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
}
