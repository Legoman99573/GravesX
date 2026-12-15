package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves list} arguments.
 */
public class ListTabCompleter extends GravesSubTabCompleter {
    public ListTabCompleter(Graves plugin) {
        super(plugin, "list", "gui");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.gui");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.gui.other", (Player) commandSender)) {

            if (args.length == 2) {
                addOnlinePlayerSuggestions(commandSender, args[1], stringList);
            }
        }
    }
}
