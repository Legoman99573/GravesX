package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;

/**
 * Tab completion for {@code /graves dump}, which takes no arguments.
 */
public class DumpTabCompleter extends GravesSubTabCompleter {
    public DumpTabCompleter(Graves plugin) {
        super(plugin, "dump");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.dump");
    }
}
