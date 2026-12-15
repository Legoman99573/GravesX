package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.type.Grave;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Handles {@code /graves virtual [player]} and its {@code open} alias.
 */
public class VirtualSubCommand extends GravesSubCommand {
    public VirtualSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "virtual", "open");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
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
}
