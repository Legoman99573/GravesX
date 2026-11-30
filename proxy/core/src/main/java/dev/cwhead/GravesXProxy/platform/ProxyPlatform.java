package dev.cwhead.GravesXProxy.platform;

import dev.cwhead.GravesXProxy.ProxyCore;
import java.util.Collection;
import java.util.UUID;
import java.util.function.Consumer;

/**
 *  Thin abstraction over Velocity / BungeeCord so all logic lives in {@link ProxyCore}.
 */
public interface ProxyPlatform {
    /**
     * Names of every server registered on the proxy.
     *
     * @return the server names, in the proxy's spelling
     */
    Collection<String> serverNames();

    /**
     * Name of the server the player is currently on, or null if unknown/offline.
     *
     * @param player UUID of the player
     * @return the server name, or null if the player is offline or connecting
     */
    String currentServer(UUID player);

    /**
     * Sends a plugin message to the backend the player is currently connected to.
     *
     * @param player UUID of the player whose server should receive it
     * @param data the signed message
     */
    void sendToBackend(UUID player, byte[] data);

    /**
     *  Connects the player to a server; callback receives whether it succeeded.
     *
     * @param player UUID of the player
     * @param server the server to send them to
     * @param result receives true if the player was connected, false otherwise
     */
    void connect(UUID player, String server, Consumer<Boolean> result);

    /**
     * Sends a legacy ('&amp;' or section colored) chat message to a player.
     *
     * @param player UUID of the player; ignored if offline
     * @param legacyText the message with {@code &} colour codes
     */
    void message(UUID player, String legacyText);

    /**
     * Runs a task on the proxy scheduler after a delay.
     *
     * @param task the task to run
     * @param delayMillis how long to wait, in milliseconds
     */
    void runLater(Runnable task, long delayMillis);

    /**
     * Logs an info line to the proxy console.
     *
     * @param message the text to log
     */
    void info(String message);

    /**
     * Logs a warning to the proxy console.
     *
     * @param message the text to log
     */
    void warn(String message);
}
