package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * Tab completion for {@code /graves network} arguments.
 */
public class NetworkTabCompleter extends GravesSubTabCompleter {
    public NetworkTabCompleter(Graves plugin) {
        super(plugin, "network", "servers", "net");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return plugin.getProxyBridge() != null && isPlayerWithPermission(commandSender, "graves.network");
    }

    @Override
    public List<String> getSuggestedNames() {
        return List.of("network");
    }

    @Override
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
        if (plugin.getProxyBridge() != null) {
            stringList.addAll(plugin.getProxyBridge().tabComplete(commandSender, args));
        }
    }
}
