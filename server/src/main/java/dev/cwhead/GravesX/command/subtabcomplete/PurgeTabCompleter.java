package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import com.ranull.graves.type.Grave;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Tab completion for {@code /graves purge} arguments.
 */
public class PurgeTabCompleter extends GravesSubTabCompleter {
    public PurgeTabCompleter(Graves plugin) {
        super(plugin, "purge");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.purge");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.debug", ((Player) commandSender).getPlayer())) {

            if (args.length == 2) {
                stringList.add("graves");
                stringList.add("grave");
                stringList.add("player");
                stringList.add("offline-player");
                stringList.add("holograms");
                stringList.add("hologram");
                stringList.add("grave-specific");
                stringList.add("grave-uuid");
                stringList.add("abandon");
                stringList.add("abandoned");
            }

            if ((args.length == 3 && args[1].equals("offline-player"))
                    || (args.length == 3 && args[1].equals("player"))) {
                addOnlinePlayerSuggestions(commandSender, args[2], stringList);
            }

            if ((args.length == 3 && args[1].equals("grave-specific"))
                    || (args.length == 3 && args[1].equals("grave-uuid"))) {
                String partialInput = args[2];
                List<Grave> graveList = new ArrayList<>(plugin.getCacheManager().getGraveMap().values());

                for (Grave grave : graveList) {
                    String uuid = grave.getUUID().toString();
                    if (uuid.startsWith(partialInput)) {
                        stringList.add(grave.getUUID().toString());
                    }
                }
            }
        }
    }
}
