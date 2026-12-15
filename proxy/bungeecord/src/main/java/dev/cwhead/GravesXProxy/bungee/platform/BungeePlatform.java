package dev.cwhead.GravesXProxy.bungee.platform;

import dev.cwhead.GravesXProxy.protocol.Protocol;
import dev.cwhead.GravesXProxy.platform.ProxyPlatform;
import dev.cwhead.GravesXProxy.bungee.message.BungeeMessageFormatter;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.config.ServerInfo;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.plugin.Plugin;

import java.util.Collection;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * BungeeCord implementation of {@link ProxyPlatform}.
 */
public final class BungeePlatform implements ProxyPlatform {
    private final Plugin plugin;
    private final BooleanSupplier miniMessage;

    /**
     * Creates the BungeeCord platform.
     *
     * @param plugin the GravesX BungeeCord plugin
     * @param miniMessage tells whether the config has MiniMessage enabled
     */
    public BungeePlatform(Plugin plugin, BooleanSupplier miniMessage) {
        this.plugin = plugin;
        this.miniMessage = miniMessage;
    }

    /**
     * Formats text with '&' codes (and the MiniMessage subset, if enabled in the config).
     *
     * @param text the text
     * @return the chat components
     */
    public BaseComponent[] format(String text) {
        return BungeeMessageFormatter.format(text, miniMessage.getAsBoolean());
    }

    /**
     * Lists every server registered on the proxy.
     *
     * @return the server names
     */
    @Override
    public Collection<String> serverNames() {
        return plugin.getProxy().getServers().keySet();
    }

    /**
     * Gets the server a player is on.
     *
     * @param player UUID of the player
     * @return the server name, or null if offline or connecting
     */
    @Override
    public String currentServer(UUID player) {
        ProxiedPlayer p = plugin.getProxy().getPlayer(player);
        return (p == null || p.getServer() == null) ? null : p.getServer().getInfo().getName();
    }

    /**
     * Sends a GravesX message to the server the player is on.
     *
     * @param player UUID of the player
     * @param data the signed message
     */
    @Override
    public void sendToBackend(UUID player, byte[] data) {
        ProxiedPlayer p = plugin.getProxy().getPlayer(player);

        if (p != null && p.getServer() != null) {
            p.getServer().sendData(Protocol.CHANNEL, data);
        }
    }

    /**
     * Sends a player to another server.
     *
     * @param player UUID of the player
     * @param server the server to send them to
     * @param result receives true if the player was connected, false otherwise
     */
    @Override
    public void connect(UUID player, String server, Consumer<Boolean> result) {
        ProxiedPlayer p = plugin.getProxy().getPlayer(player);
        ServerInfo info = plugin.getProxy().getServerInfo(server);

        if (p == null || info == null) {
            result.accept(false);
            return;
        }

        p.connect(info, (success, error) -> result.accept(success != null && success));
    }

    /**
     * Sends a chat message to a player.
     *
     * @param player UUID of the player; ignored if offline
     * @param text the message with {@code &} colour codes
     */
    @Override
    public void message(UUID player, String text) {
        ProxiedPlayer p = plugin.getProxy().getPlayer(player);

        if (p != null) {
            p.sendMessage(format(text));
        }
    }

    /**
     * Runs a task on the BungeeCord scheduler after a delay.
     *
     * @param task the task to run
     * @param delayMillis how long to wait, in milliseconds
     */
    @Override
    public void runLater(Runnable task, long delayMillis) {
        plugin.getProxy().getScheduler().schedule(plugin, task, delayMillis, TimeUnit.MILLISECONDS);
    }

    /**
     * Logs an info line.
     *
     * @param message the text to log
     */
    @Override
    public void info(String message) {
        plugin.getLogger().info(message);
    }

    /**
     * Logs a warning.
     *
     * @param message the text to log
     */
    @Override
    public void warn(String message) {
        plugin.getLogger().warning(message);
    }
}
