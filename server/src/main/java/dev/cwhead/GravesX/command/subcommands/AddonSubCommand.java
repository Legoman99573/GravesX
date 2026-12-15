package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import dev.cwhead.GravesX.util.PluginDownloadUtil;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.IOException;
import java.util.Locale;

/**
 * Handles {@code /graves addon {addon}}.
 */
public class AddonSubCommand extends GravesSubCommand {
    public AddonSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "addon", "addons");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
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
}
