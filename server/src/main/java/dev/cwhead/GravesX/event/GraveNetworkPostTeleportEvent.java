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
 * Fired on the <b>target</b> server after the player has been moved to the grave.
 * <p>
 * Like {@link GravePostTeleportEvent}, cancelling it rolls the teleport back: the player is sent back to
 * the source server, or back to {@link #getFrom()} when the grave was on the server they were already on.
 * </p>
 */
public class GraveNetworkPostTeleportEvent extends GraveNetworkEvent {
    private static final HandlerList HANDLERS = new HandlerList();

    private final @NotNull Grave grave;
    private final @NotNull Location from;
    private final @NotNull Location to;

    /**
     * Constructs a new {@code GraveNetworkPostTeleportEvent}.
     * @param player       The player who teleported.
     * @param sourceServer The server the teleport started on, or null if unknown.
     * @param targetServer This server's proxy name.
     * @param grave        The grave teleported to.
     * @param from         Where the player was on this server before the teleport (their arrival point when cross-server).
     * @param to           Where the player is now.
     */
    public GraveNetworkPostTeleportEvent(@NotNull Player player, @Nullable String sourceServer, @NotNull String targetServer,
                                         @NotNull Grave grave, @NotNull Location from, @NotNull Location to) {
        super(player, sourceServer, targetServer);
        this.grave = Objects.requireNonNull(grave, "grave");
        this.from = Objects.requireNonNull(from, "from").clone();
        this.to = Objects.requireNonNull(to, "to").clone();
    }

    /**
     * Gets the grave teleported to.
     * @return The grave.
     */
    public @NotNull Grave getGrave() {
        return grave;
    }

    /**
     * Gets where the player was on this server before the teleport.
     * @return A copy of the location.
     */
    public @NotNull Location getFrom() {
        return from.clone();
    }

    /**
     * Gets where the player is after the teleport.
     * @return A copy of the location.
     */
    public @NotNull Location getTo() {
        return to.clone();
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
