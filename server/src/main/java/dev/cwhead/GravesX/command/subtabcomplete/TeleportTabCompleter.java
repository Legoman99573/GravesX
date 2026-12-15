package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves teleport} arguments.
 */
public class TeleportTabCompleter extends GravesSubTabCompleter {
    public TeleportTabCompleter(Graves plugin) {
        super(plugin, "teleport", "tp");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isPlayerWithPermission(commandSender, "graves.teleport.command");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.others", (Player) commandSender)) {
            plugin.getServer().getOnlinePlayers().forEach(player -> stringList.add(player.getName()));
        }
    }
}
