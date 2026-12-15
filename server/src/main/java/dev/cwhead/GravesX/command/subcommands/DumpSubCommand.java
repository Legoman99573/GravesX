package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Handles {@code /graves dump}.
 */
public class DumpSubCommand extends GravesSubCommand {
    public DumpSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "dump");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.dump", ((Player) commandSender).getPlayer())) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Running dump functions...");
            plugin.dumpServerInfo(commandSender);
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }
}
