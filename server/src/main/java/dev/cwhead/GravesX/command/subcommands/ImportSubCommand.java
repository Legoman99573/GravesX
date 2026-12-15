package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.type.Grave;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Handles {@code /graves import {plugin}} and its confirmation step.
 */
public class ImportSubCommand extends GravesSubCommand {
    private final Set<UUID> pendingImports = new HashSet<>();
    private boolean consolePendingImport = false;

    public ImportSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "import");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        if (args == null || args.length == 0) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Usage: /graves import {plugin}");
            return;
        }

        String sub = args[1].toLowerCase(Locale.ROOT);

        boolean isConsole = !(commandSender instanceof Player);
        Player player = isConsole ? null : (Player) commandSender;

        if (!isConsole) {
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.import", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }
        }

        if (sub.equals("angelchest")) {
            if (isConsole) {
                consolePendingImport = true;
            } else {
                pendingImports.add(player.getUniqueId());
            }

            plugin.debugMessage(plugin.getImportManager().countAngelChestStatusText(), 1);
            plugin.debugMessage(plugin.getImportManager().listAngelChestMissingWorldText(), 2);

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET +
                    "This will import " + ChatColor.RED + plugin.getImportManager().countAngelChestImportableOnly() + ChatColor.RESET + " graves from AngelChest. This may create many graves and cannot be undone.\n" +
                    "You bear in mind that hex color codes may not convert over.\n" +
                    ChatColor.YELLOW + "Type " + ChatColor.RED + "/graves import confirm" + ChatColor.YELLOW + " to proceed.");
            return;
        }

        if (sub.equals("confirm")) {
            boolean allowed = isConsole ? consolePendingImport : pendingImports.remove(player.getUniqueId());

            if (!allowed) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET +
                        "No pending import request. Run /graves import {plugin} first.");
                return;
            }

            if (isConsole) {
                consolePendingImport = false;
            }

            List<Grave> graveList = plugin.getImportManager().importExternalPluginAngelChest();

            int placed = 0;
            for (Grave grave : graveList) {
                plugin.getDataManager().addGrave(grave);
                if (grave.getLocationDeath() != null) {
                    plugin.getGraveManager().placeGrave(grave.getLocationDeath(), grave);
                    placed++;
                }
            }

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET +
                    "Imported " + graveList.size() + " graves from AngelChest"
                    + (placed != graveList.size()
                    ? (" (" + placed + " placed, " + (graveList.size() - placed) + " skipped due to missing location)")
                    : "")
                    + ".");
            return;
        }

        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                + "Usage: /graves import {plugin}");
    }
}
