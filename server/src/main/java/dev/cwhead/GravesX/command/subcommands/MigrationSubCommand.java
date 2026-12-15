package dev.cwhead.GravesX.command.subcommands;

import com.ranull.graves.Graves;
import com.ranull.graves.command.GravesCommand;
import com.ranull.graves.data.EntityData;
import com.ranull.graves.data.HologramData;
import com.ranull.graves.type.Grave;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Handles {@code /graves migration holograms [confirm]}.
 */
public class MigrationSubCommand extends GravesSubCommand {
    private final Set<UUID> pendingHologramMigrations = new HashSet<>();
    private boolean consolePendingHologramMigration = false;

    public MigrationSubCommand(Graves plugin, GravesCommand gravesCommand) {
        super(plugin, gravesCommand, "migration", "migrate");
    }

    @Override
    public void execute(CommandSender commandSender, String[] args) {
        boolean isConsole = !(commandSender instanceof Player);
        Player player = isConsole ? null : (Player) commandSender;

        if (!isConsole && !plugin.getPermissionManager().hasGrantedPermission("graves.migration", player)) {
            plugin.getEntityManager().sendMessage("message.permission-denied", player);
            return;
        }

        if (args.length < 2) {
            sendMigrationList(commandSender);
            return;
        }

        if (!args[1].equalsIgnoreCase("holograms") && !args[1].equalsIgnoreCase("hologram")) {
            sendMigrationList(commandSender);
            return;
        }

        if (!plugin.getVersionManager().isHasTextDisplays()) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "TextDisplay holograms are not supported on this server version.");
            return;
        }

        if (args.length >= 3 && args[2].equalsIgnoreCase("confirm")) {
            boolean allowed = isConsole ? consolePendingHologramMigration : pendingHologramMigrations.remove(player.getUniqueId());

            if (!allowed) {
                commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                        + "No pending hologram migration request. Run /graves migration holograms first.");
                return;
            }

            if (isConsole) {
                consolePendingHologramMigration = false;
            }

            int migrated = migrateArmorStandHologramsToTextDisplays();

            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Hologram migration complete. Graves migrated to the modern TextDisplay system: "
                    + ChatColor.RED + migrated + ChatColor.RESET + ".");
            return;
        }

        if (args.length > 2) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "Usage: /graves migration holograms confirm");
            return;
        }

        Set<UUID> graveUUIDs = getArmorStandHologramGraveUUIDs();
        if (graveUUIDs.isEmpty()) {
            commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                    + "No ArmorStand grave holograms were found to migrate.");
            return;
        }

        if (isConsole) {
            consolePendingHologramMigration = true;
        } else {
            pendingHologramMigrations.add(player.getUniqueId());
        }

        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                + "This will migrate all ArmorStand grave holograms for " + ChatColor.RED + graveUUIDs.size() + ChatColor.RESET
                + " graves to TextDisplay holograms. This may take time.\n"
                + ChatColor.YELLOW + "Type " + ChatColor.RED + "/graves migration holograms confirm"
                + ChatColor.YELLOW + " to proceed.");
    }

    private int migrateArmorStandHologramsToTextDisplays() {
        Set<UUID> graveUUIDs = getArmorStandHologramGraveUUIDs();
        int migrated = 0;

        for (UUID graveUUID : graveUUIDs) {
            Grave grave = plugin.getCacheManager().getGraveMap().get(graveUUID);
            if (grave == null || grave.getLocationDeath() == null || grave.getLocationDeath().getWorld() == null) {
                continue;
            }

            boolean hasTextDisplay = hasHologramBackend(graveUUID, HologramData.Backend.TEXT_DISPLAY);

            plugin.getArmorStandManager().removeHologram(grave);
            plugin.getArmorStandManager().purgeWorldArmorStandHolograms(grave);
            if (!hasTextDisplay) {
                plugin.getTextDisplayManager().createHologram(grave.getLocationDeath(), grave);
            }

            migrated++;
        }

        return migrated;
    }

    private void sendMigrationList(CommandSender commandSender) {
        commandSender.sendMessage(ChatColor.RED + "☠" + ChatColor.DARK_GRAY + " » " + ChatColor.RESET
                + "Available migrations:");
        commandSender.sendMessage(ChatColor.RED + "/graves migration holograms " + ChatColor.DARK_GRAY + "-"
                + ChatColor.RESET + " Migrate ArmorStand grave holograms to TextDisplay holograms");
    }

    private Set<UUID> getArmorStandHologramGraveUUIDs() {
        Set<UUID> graveUUIDs = new HashSet<>();

        for (EntityData entityData : new ArrayList<>(plugin.getCacheManager().getEntityMap().values())) {
            if (!(entityData instanceof HologramData hologramData)) {
                continue;
            }

            if (hologramData.getBackend() != HologramData.Backend.ARMOR_STAND) {
                continue;
            }

            UUID graveUUID = hologramData.getUUIDGrave();
            if (graveUUID != null && plugin.getCacheManager().getGraveMap().containsKey(graveUUID)) {
                graveUUIDs.add(graveUUID);
            }
        }

        return graveUUIDs;
    }

    private boolean hasHologramBackend(UUID graveUUID, HologramData.Backend backend) {
        if (graveUUID == null || backend == null) {
            return false;
        }

        for (EntityData entityData : new ArrayList<>(plugin.getCacheManager().getEntityMap().values())) {
            if (entityData instanceof HologramData hologramData
                    && graveUUID.equals(hologramData.getUUIDGrave())
                    && hologramData.getBackend() == backend) {
                return true;
            }
        }

        return false;
    }
}
