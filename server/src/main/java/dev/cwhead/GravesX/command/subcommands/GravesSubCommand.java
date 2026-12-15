package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import org.bukkit.command.CommandSender;

import java.util.List;

/**
 * Base class for every {@code /graves} subcommand. Subcommands are registered with
 * {@link GravesCommand}, which dispatches to them by name or alias.
 */
public abstract class GravesSubCommand {
    protected final Graves plugin;
    private final GravesCommand gravesCommand;
    private final List<String> aliases;

    /**
     * @param plugin        The Graves plugin instance.
     * @param gravesCommand The parent {@code /graves} command.
     * @param aliases       The subcommand's name followed by any aliases, all lowercase.
     */
    protected GravesSubCommand(Graves plugin, GravesCommand gravesCommand, String... aliases) {
        this.plugin = plugin;
        this.gravesCommand = gravesCommand;
        this.aliases = List.of(aliases);
    }

    /**
     * @return The subcommand's name followed by any aliases, all lowercase.
     */
    public List<String> getAliases() {
        return aliases;
    }

    /**
     * Runs the subcommand.
     *
     * @param commandSender The command sender.
     * @param args          The full argument array, where {@code args[0]} is the subcommand name.
     */
    public abstract void execute(CommandSender commandSender, String[] args);

    /**
     * Sends the {@code /graves} help menu to the command sender.
     *
     * @param sender The command sender.
     */
    protected void sendHelpMenu(CommandSender sender) {
        gravesCommand.sendHelpMenu(sender);
    }
}
