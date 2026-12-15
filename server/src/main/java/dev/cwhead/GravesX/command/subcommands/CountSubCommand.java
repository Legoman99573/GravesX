package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.type.Grave;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.UUID;

/**
 * Handles {@code /graves count world|player ...}.
 */
public class CountSubCommand extends GravesSubCommand {
    public CountSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "count");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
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
