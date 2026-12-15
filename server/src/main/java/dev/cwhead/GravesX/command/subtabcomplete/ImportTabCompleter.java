package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves import} arguments.
 */
public class ImportTabCompleter extends GravesSubTabCompleter {
    public ImportTabCompleter(Graves plugin) {
        super(plugin, "import");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isPlayerWithPermission(commandSender, "graves.import");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.import", ((Player) commandSender).getPlayer())) {
            stringList.add("AngelChest");
            stringList.add("angelchest");
            stringList.add("confirm");
        }
    }
}
