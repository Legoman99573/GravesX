package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves debug} arguments.
 */
public class DebugTabCompleter extends GravesSubTabCompleter {
    public DebugTabCompleter(Graves plugin) {
        super(plugin, "debug");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.debug");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.debug", ((Player) commandSender).getPlayer())) {
            stringList.add("0");
            stringList.add("1");
            stringList.add("2");
        }
    }
}
