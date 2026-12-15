package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Tab completion for {@code /graves count} arguments.
 */
public class CountTabCompleter extends GravesSubTabCompleter {
    public CountTabCompleter(Graves plugin) {
        super(plugin, "count");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.count");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.count", ((Player) commandSender).getPlayer())) {

            if (args.length == 2) {
                stringList.add("world");
                stringList.add("player");
            } else if (args.length == 3) {
                if (args[1].equalsIgnoreCase("world")) {
                    String partialInput = args[2].toLowerCase(Locale.ROOT);
                    for (World world : Bukkit.getWorlds()) {
                        String worldName = world.getName();
                        if (worldName.toLowerCase(Locale.ROOT).startsWith(partialInput)) {
                            stringList.add(worldName);
                        }
                    }
                } else if (args[1].equalsIgnoreCase("player")) {
                    addOnlinePlayerSuggestions(commandSender, args[2], stringList);
                }
            } else if (args.length == 4 && args[1].equalsIgnoreCase("player")) {
                String partialInput = args[3].toLowerCase(Locale.ROOT);
                for (World world : Bukkit.getWorlds()) {
                    String worldName = world.getName();
                    if (worldName.toLowerCase(Locale.ROOT).startsWith(partialInput)) {
                        stringList.add(worldName);
                    }
                }
            }
        }
    }
}
