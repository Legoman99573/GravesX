package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;

/**
 * Tab completion for {@code /graves reload}, which takes no arguments.
 */
public class ReloadTabCompleter extends GravesSubTabCompleter {
    public ReloadTabCompleter(Graves plugin) {
        super(plugin, "reload");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return isConsoleOrHasPermission(commandSender, "graves.reload");
    }
}
