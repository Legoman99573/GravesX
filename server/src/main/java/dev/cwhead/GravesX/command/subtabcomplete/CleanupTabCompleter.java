package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;

/**
 * Tab completion for {@code /graves cleanup}, which takes no arguments.
 */
public class CleanupTabCompleter extends GravesSubTabCompleter {
    public CleanupTabCompleter(Graves plugin) {
        super(plugin, "cleanup");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.cleanup");
    }
}
