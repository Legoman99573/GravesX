package dev.cwhead.GravesX.command.subtabcomplete;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesTabCompleter;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Base class for tab completion of a {@code /graves} subcommand. Each instance decides whether
 * its name is suggested as a first argument and suggests its own further arguments. Instances
 * are registered with {@link GravesTabCompleter}, which dispatches to them by name or alias.
 */
public abstract class GravesSubTabCompleter {
    protected final Graves plugin;
    private final List<String> aliases;

    /**
     * @param plugin  The Graves plugin instance.
     * @param aliases The subcommand's name followed by any aliases, all lowercase.
     */
    protected GravesSubTabCompleter(Graves plugin, String... aliases) {
        this.plugin = plugin;
        this.aliases = List.of(aliases);
    }

    /**
     * @return The subcommand's name followed by any aliases, all lowercase.
     */
    public List<String> getAliases() {
        return aliases;
    }

    /**
     * @return The names suggested for the first argument when {@link #isVisible} passes.
     *         Defaults to every alias.
     */
    public List<String> getSuggestedNames() {
        return aliases;
    }

    /**
     * Whether the subcommand's names are suggested to the sender as a first argument.
     *
     * @param commandSender The command sender.
     * @return {@code true} to suggest the names.
     */
    public abstract boolean isVisible(CommandSender commandSender);

    /**
     * Adds suggestions for the subcommand's arguments. Does nothing by default.
     *
     * @param commandSender The command sender.
     * @param args          The full argument array, where {@code args[0]} is the subcommand name.
     * @param stringList    The list to add suggestions to.
     */
    public void tabComplete(CommandSender commandSender, String[] args, List<String> stringList) {
    }

    /**
     * @return {@code true} if the sender is not a player, or is a player granted the permission.
     */
    protected boolean isConsoleOrHasPermission(CommandSender commandSender, String permission) {
        return !(commandSender instanceof Player player)
                || plugin.getPermissionManager().hasGrantedPermission(permission, player);
    }

    /**
     * @return {@code true} if the sender is a player granted the permission.
     */
    protected boolean isPlayerWithPermission(CommandSender commandSender, String permission) {
        return commandSender instanceof Player player
                && plugin.getPermissionManager().hasGrantedPermission(permission, player);
    }

    /**
     * Adds names of online players matching the partial input to the suggestion list.
     * Only online players are suggested: resolving offline player names reads each player's
     * data file from disk on the main thread, which stalls servers with large player bases.
     * Offline player names typed in full are still accepted by the commands themselves.
     */
    protected void addOnlinePlayerSuggestions(CommandSender commandSender, String input, List<String> stringList) {
        String partialInput = input.trim().toLowerCase(Locale.ROOT);
        Player viewer = commandSender instanceof Player ? (Player) commandSender : null;

        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (stringList.size() >= 25) {
                break;
            }

            if (viewer != null && !viewer.canSee(player)) {
                continue;
            }

            String playerName = player.getName();
            if (playerName.toLowerCase(Locale.ROOT).startsWith(partialInput)) {
                stringList.add(playerName);
            }
        }
    }
}
