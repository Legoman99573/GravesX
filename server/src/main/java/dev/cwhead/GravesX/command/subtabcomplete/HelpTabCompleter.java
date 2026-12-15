package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import org.bukkit.command.CommandSender;

/**
 * Tab completion for {@code /graves help}, which takes no arguments.
 */
public class HelpTabCompleter extends GravesSubTabCompleter {
    public HelpTabCompleter(Graves plugin) {
        super(plugin, "help");
    }

    @Override
    public boolean isVisible(CommandSender commandSender) {
        return true;
    }
}
