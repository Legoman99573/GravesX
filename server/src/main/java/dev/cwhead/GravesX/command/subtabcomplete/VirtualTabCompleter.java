package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves virtual} arguments.
 */
public class VirtualTabCompleter extends GravesSubTabCompleter {
    public VirtualTabCompleter(Graves plugin) {
        super(plugin, "virtual", "open");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.virtual.command");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.virtual.command.others", (Player) commandSender)) {
            if (args.length == 2) {
                addOnlinePlayerSuggestions(commandSender, args[1], stringList);
            }
        }
    }
}
