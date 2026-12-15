package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves addon} arguments.
 */
public class AddonTabCompleter extends GravesSubTabCompleter {
    public AddonTabCompleter(Graves plugin) {
        super(plugin, "addon", "addons");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.download.addons");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.download.addon", ((Player) commandSender).getPlayer())) {
            stringList.add("LandProtection");
        }
    }
}
