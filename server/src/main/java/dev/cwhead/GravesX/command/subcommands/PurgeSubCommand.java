package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.type.Grave;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Handles {@code /graves purge {type}}.
 */
public class PurgeSubCommand extends GravesSubCommand {
    public PurgeSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "purge");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        if (!(commandSender instanceof Player) || plugin.getPermissionManager().hasGrantedPermission("graves.purge", ((Player) commandSender).getPlayer())) {
            if (args.length < 2) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "Please specify a subcommand.");
                return;
            }

            String subcommand = args[1].toLowerCase(Locale.ROOT);
            switch (subcommand) {
                case "holograms", "hologram" -> {
                    int count = 0;
                    for (World world : plugin.getServer().getWorlds()) {
                        for (Entity entity : world.getEntities()) {
                            if (entity.getScoreboardTags().contains("graveHologram")) {
                                entity.remove();
                                count++;
                            }
                        }
                    }
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » "
                            + ChatColor.RESET + count + " holograms purged.");
                }
                case "player", "offline-player" -> {
                    if (args.length < 3) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Please specify an offline player's name.");
                        return;
                    }

                    String targetOfflinePlayerName = args[2];
                    OfflinePlayer targetOfflinePlayer = Bukkit.getOfflinePlayer(targetOfflinePlayerName);

                    if (!targetOfflinePlayer.hasPlayedBefore()) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Player not found or has never played on this server.");
                        return;
                    }

                    UUID offlinePlayerUUID = targetOfflinePlayer.getUniqueId();
                    boolean offlineGraveFound = false;

                    for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                        if (grave.getOwnerUUID().equals(offlinePlayerUUID)) {
                            plugin.getGraveManager().removeGrave(grave);
                            offlineGraveFound = true;
                        }
                    }

                    if (offlineGraveFound) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Graves of offline player " + targetOfflinePlayerName + " purged.");
                    } else {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "No graves found for offline player " + targetOfflinePlayerName + ".");
                    }
                }
                case "grave-specific", "grave-uuid" -> {
                    if (args.length < 3) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Please specify a grave UUID.");
                        return;
                    }

                    final UUID graveUUIDTarget;
                    try {
                        graveUUIDTarget = UUID.fromString(args[2]);
                    } catch (IllegalArgumentException e) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Invalid UUID format.");
                        return;
                    }

                    Grave target = null;
                    for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                        if (graveUUIDTarget.equals(grave.getUUID())) {
                            target = grave;
                            break;
                        }
                    }

                    if (target == null) {
                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "No graves found for UUID " + args[2] + ".");
                        return;
                    }

                    final Grave grave = target;

                    // Purge must be performed on the main/region-safe thread (no blocking)
                    plugin.getSchedulerManager().runTask(() -> {
                        plugin.getGraveManager().removeGrave(grave);

                        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                                + "Grave UUID " + graveUUIDTarget + " purged.");
                    });
                }
                case "abandon", "abandoned" -> {
                    int purged = 0;
                    List<Grave> gravesToPurge = new ArrayList<>();

                    for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
                        if (plugin.getGraveManager().isGraveAbandoned(grave)) {
                            gravesToPurge.add(grave);
                        }
                    }

                    for (Grave grave : gravesToPurge) {
                        plugin.getGraveManager().removeGrave(grave);
                        purged++;
                    }

                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " +
                            ChatColor.RESET + purged + " abandoned grave(s) purged.");
                }
                default -> {
                    List<Grave> allGraves = new ArrayList<>(plugin.getCacheManager().getGraveMap().values());
                    for (Grave grave : allGraves) {
                        plugin.getGraveManager().removeGrave(grave);
                    }
                    commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                            + allGraves.size() + " graves purged.");
                }
            }
        } else {
            plugin.getEntityManager().sendMessage("message.permission-denied", (Player) commandSender);
        }
    }
}
