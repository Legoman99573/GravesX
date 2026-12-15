package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Handles {@code /graves reload}.
 */
public class ReloadSubCommand extends GravesSubCommand {
    public ReloadSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "reload");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.reload", ((Player) commandSender).getPlayer())) {

            Plugin skriptPlugin = plugin.getServer().getPluginManager().getPlugin("Skript");
            if (skriptPlugin != null && skriptPlugin.isEnabled()) {
                plugin.getLogger().warning("Skript v." + skriptPlugin.getDescription().getVersion() + " detected. Skript Integration option will only take effect on restart.");
            }

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Reloading " + plugin.getName() + "...");

            final long start = System.nanoTime();
            plugin.reloadAsync().whenComplete((unused, error) -> {
                Runnable notifySender = () -> {
                    if (error != null) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Reload failed or could not start. Check the server log for details.");
                        return;
                    }
                    final long tookMs = (System.nanoTime() - start) / 1_000_000L;
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + plugin.getName() + " reloaded. " + ChatColor.DARK_GRAY + "(" + tookMs + "ms)");
                };
                if (commandSender instanceof Player player) {
                    plugin.getSchedulerManager().execute(player, notifySender);
                } else {
                    plugin.getSchedulerManager().runTask(notifySender);
                }
            });
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }
}
