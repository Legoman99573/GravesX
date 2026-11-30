package dev.cwhead.GravesX.event;

import dev.cwhead.GravesX.event.graveevent.GraveNetworkEvent;
import dev.cwhead.GravesX.proxy.NetworkGrave;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Fired on the <b>source</b> server when a player asks to teleport to a grave on the network
 * (from the grave list GUI or {@code /graves network tp}), before the teleport delay and before
 * the proxy is contacted.
 * <p>
 * Cancelling it stops the teleport before anything happens.
 * </p>
 */
public class GraveNetworkPreTeleportEvent extends GraveNetworkEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final @NotNull UUID graveUUID;
    private final @Nullable NetworkGrave networkGrave;

    /**
     * Constructs a new {@code GraveNetworkPreTeleportEvent}.
     * @param player       The player teleporting.
     * @param sourceServer This server's proxy name, or null if unknown.
     * @param targetServer The server the grave is on.
     * @param graveUUID    The UUID of the grave being teleported to.
     * @param networkGrave The grave's details when it was picked in the grave list GUI, or null when picked by command.
     */
    public GraveNetworkPreTeleportEvent(@NotNull Player player, @Nullable String sourceServer, @NotNull String targetServer,
                                        @NotNull UUID graveUUID, @Nullable NetworkGrave networkGrave) {
        super(player, sourceServer, targetServer);
        this.graveUUID = Objects.requireNonNull(graveUUID, "graveUUID");
        this.networkGrave = networkGrave;
    }

    /**
     * Gets the UUID of the grave being teleported to.
     * @return The grave UUID.
     */
    public @NotNull UUID getGraveUUID() {
        return graveUUID;
    }

    /**
     * Gets the grave's world, coordinates and age as reported by the proxy.
     * @return The network grave, or null when the teleport was started by command rather than the grave list GUI.
     */
    public @Nullable NetworkGrave getNetworkGrave() {
        return networkGrave;
    }

    /**
     * Gets the handlers listening to this event.
     *
     * @return the handler list
     */
    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    /**
     * Gets the handlers listening to this event type.
     *
     * @return the handler list
     */
    public static @NotNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
