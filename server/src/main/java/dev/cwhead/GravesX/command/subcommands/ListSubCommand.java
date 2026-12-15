package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.util.StringUtil;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * Handles {@code /graves list [player]} and its {@code gui} alias.
 */
public class ListSubCommand extends GravesSubCommand {
    public ListSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "list", "gui");
    }

    /**
     *  Sends an owner-specific, localized message with the normal formatting pipeline.
     */
    private void sendLocalizedNoGraves(Player viewer, String key, String ownerName) {
        String message = plugin.getLanguageManager().get(viewer, key);

        if (message == null || message.isEmpty())
            return;
        String prefix = plugin.getLanguageManager().get(viewer, "message.prefix");
        String combined = (prefix == null ? "" : prefix) + message.replace("%owner_name%", ownerName);
        String formatted = StringUtil.parseString(combined, viewer, plugin);

        if (plugin.getIntegrationManager().hasMiniMessage()) {
            MiniMessage.sendMessage(viewer, formatted);
        } else {
            viewer.sendMessage(formatted);
        }
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        if (commandSender instanceof Player player) {

            if (args.length == 1) {
                if (plugin.getPermissionManager().hasGrantedPermission("graves.gui", player.getPlayer())) {
                    plugin.getGUIManager().openGraveList(player);
                } else {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player.getPlayer());
                }
            } else if (args.length == 2) {
                if (plugin.getPermissionManager().hasGrantedPermission("graves.gui.other", player.getPlayer())) {
                    OfflinePlayer otherPlayer = plugin.getServer().getOfflinePlayer(args[1]);

                    if (!plugin.getGraveManager().getGraveList(otherPlayer).isEmpty()) {
                        plugin.getGUIManager().openGraveList(player, otherPlayer.getUniqueId());
                    } else {
                        sendLocalizedNoGraves(player, "message.empty-other", args[1]);
                    }
                } else {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player);
                }
            }
        } else {
            sendHelpMenu(commandSender);
        }
    }
}
