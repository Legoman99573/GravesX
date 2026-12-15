package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

/**
 * Handles {@code /graves network} for Velocity/BungeeCord networks.
 */
public class NetworkSubCommand extends GravesSubCommand {
    public NetworkSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "network", "servers", "net");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        if (plugin.getProxyBridge() == null) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Proxy support is disabled in the GravesX config.");
            return;
        }

        plugin.getProxyBridge().handleCommand(commandSender, args);
    }
}
