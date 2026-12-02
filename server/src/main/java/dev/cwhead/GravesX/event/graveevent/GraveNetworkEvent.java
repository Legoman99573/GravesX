package dev.cwhead.GravesX.event.graveevent;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * Base class for grave teleports across a Velocity/BungeeCord network.
 * <p>
 * A network teleport touches two servers: the <em>source</em> server the player starts on and the
 * <em>target</em> server the grave is on (they are the same when the grave is on the current server).
 * Each stage fires on the server where it happens, so a plugin on either server can cancel it:
 * </p>
 * <ol>
 *     <li>{@code GraveNetworkPreTeleportEvent}: source server, before any delay or server switch.</li>
 *     <li>{@code GraveNetworkTeleportEvent}: target server, after arriving, before moving to the grave.</li>
 *     <li>{@code GraveNetworkPostTeleportEvent}: target server, after moving to the grave.</li>
 * </ol>
 * <p>
 * Server names are the names registered on the proxy. They may be {@code null} when the proxy has not
 * told this server its name yet.
 * </p>
 */
public abstract class GraveNetworkEvent extends Event implements Cancellable {
    private final @NotNull Player player;
    private final @Nullable String sourceServer;
    private final @NotNull String targetServer;
    private boolean cancelled;

    /**
     * Creates the event.
     *
     * @param player the player teleporting
     * @param sourceServer the server the teleport started on, or null if unknown
     * @param targetServer the server the grave is on
     */
    protected GraveNetworkEvent(@NotNull Player player, @Nullable String sourceServer, @NotNull String targetServer) {
        this.player = Objects.requireNonNull(player, "player");
        this.sourceServer = sourceServer;
        this.targetServer = Objects.requireNonNull(targetServer, "targetServer");
    }

    /**
     * Gets the player being teleported.
     * @return The player.
     */
    public @NotNull Player getPlayer() {
        return player;
    }

    /**
     * Gets the unique ID of the player being teleported.
     * @return The player's unique ID.
     */
    public @NotNull UUID getPlayerUniqueId() {
        return player.getUniqueId();
    }

    /**
     * Gets the server the teleport started on.
     * @return The source server name, or null if unknown.
     */
    public @Nullable String getSourceServer() {
        return sourceServer;
    }

    /**
     * Gets the server the grave is on.
     * @return The target server name.
     */
    public @NotNull String getTargetServer() {
        return targetServer;
    }

    /**
     * Checks whether the player is changing servers.
     * @return {@code true} if the source and target servers differ (or the source is unknown).
     */
    public boolean isCrossServer() {
        return sourceServer == null || !sourceServer.equalsIgnoreCase(targetServer);
    }

    /**
     * Checks whether the teleport has been cancelled.
     *
     * @return true if cancelled
     */
    @Override
    public boolean isCancelled() {
        return cancelled;
    }

    /**
     * Cancels or un-cancels the teleport.
     *
     * @param cancel true to cancel
     */
    @Override
    public void setCancelled(boolean cancel) {
        this.cancelled = cancel;
    }
}
