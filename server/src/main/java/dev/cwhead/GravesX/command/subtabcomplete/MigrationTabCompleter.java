package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves migration} arguments.
 */
public class MigrationTabCompleter extends GravesSubTabCompleter {
    public MigrationTabCompleter(Graves plugin) {
        super(plugin, "migration", "migrate");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.migration");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.migration", ((Player) commandSender).getPlayer())) {
            if (args.length == 2) {
                stringList.add("holograms");
                stringList.add("hologram");
            } else if (args.length == 3
                    && (args[1].equalsIgnoreCase("holograms") || args[1].equalsIgnoreCase("hologram"))) {
                stringList.add("confirm");
            }
        }
    }
}
