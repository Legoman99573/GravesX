package dev.cwhead.GravesX.event;

import com.ranull.graves.type.Grave;
import dev.cwhead.GravesX.event.graveevent.GraveNetworkEvent;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Fired on the <b>target</b> server once the player has arrived, just before they are moved to the grave.
 * <p>
 * Cancelling it leaves the grave untouched and sends the player back to the source server
 * (or simply does not move them, when the grave was on the server they were already on).
 * The destination can be changed with {@link #setLocation(Location)}.
 * </p>
 */
public class GraveNetworkTeleportEvent extends GraveNetworkEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final @NotNull Grave grave;
    private @NotNull Location location;

    /**
     * Constructs a new {@code GraveNetworkTeleportEvent}.
     * @param player       The player teleporting.
     * @param sourceServer The server the teleport started on, or null if unknown.
     * @param targetServer This server's proxy name.
     * @param grave        The grave being teleported to.
     * @param location     Where the player will be teleported.
     */
    public GraveNetworkTeleportEvent(@NotNull Player player, @Nullable String sourceServer, @NotNull String targetServer,
                                     @NotNull Grave grave, @NotNull Location location) {
        super(player, sourceServer, targetServer);
        this.grave = Objects.requireNonNull(grave, "grave");
        this.location = Objects.requireNonNull(location, "location").clone();
    }

    /**
     * Gets the grave being teleported to.
     * @return The grave.
     */
    public @NotNull Grave getGrave() {
        return grave;
    }

    /**
     * Gets where the player will be teleported.
     * @return A copy of the destination.
     */
    public @NotNull Location getLocation() {
        return location.clone();
    }

    /**
     * Changes where the player will be teleported.
     * @param location The new destination (must have a world).
     */
    public void setLocation(@NotNull Location location) {
        Objects.requireNonNull(location, "location");
        Objects.requireNonNull(location.getWorld(), "location world");
        this.location = location.clone();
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
