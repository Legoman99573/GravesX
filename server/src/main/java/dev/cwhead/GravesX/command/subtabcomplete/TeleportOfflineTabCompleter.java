package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves tpoffline} arguments.
 */
public class TeleportOfflineTabCompleter extends GravesSubTabCompleter {
    public TeleportOfflineTabCompleter(Graves plugin) {
        super(plugin, "tpoffline", "teleportoffline");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isPlayerWithPermission(commandSender, "graves.teleport.command");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others", (Player) commandSender)) {

            if (args.length == 2) {
                addOnlinePlayerSuggestions(commandSender, args[1], stringList);
            }
        }
    }
}
