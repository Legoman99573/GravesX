package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Tab completion for {@code /graves givetoken} arguments.
 */
public class GiveTokenTabCompleter extends GravesSubTabCompleter {
    public GiveTokenTabCompleter(Graves plugin) {
        super(plugin, "givetoken");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return plugin.getRecipeManager() != null && isConsoleOrHasPermission(commandSender, "graves.givetoken");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (plugin.getRecipeManager() != null
                && (!(commandSender instanceof Player)
                || plugin.getPermissionManager().hasGrantedPermission("graves.givetoken", ((Player) commandSender).getPlayer()))) {

            if (args.length == 2) {
                plugin.getServer().getOnlinePlayers().forEach(player -> stringList.add(player.getName()));
            } else if (args.length == 3) {
                stringList.addAll(plugin.getRecipeManager().getTokenList());
            }
        }
    }
}
