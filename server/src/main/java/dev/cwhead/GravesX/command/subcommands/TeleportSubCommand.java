package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.type.Grave;
import dev.cwhead.GravesX.compatibility.CompatibilityTeleport;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Handles {@code /graves teleport [player]} and its {@code tp} alias.
 */
public class TeleportSubCommand extends GravesSubCommand {
    public TeleportSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "teleport", "tp");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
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
}
