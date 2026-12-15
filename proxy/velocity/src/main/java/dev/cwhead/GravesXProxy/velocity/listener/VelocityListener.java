package dev.cwhead.GravesXProxy.velocity.listener;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.ServerPostConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ServerConnection;
import dev.cwhead.GravesXProxy.ProxyCore;
import dev.cwhead.GravesXProxy.velocity.platform.VelocityPlatform;

/**
 * Forwards Velocity events to {@link ProxyCore}.
 */
public final class VelocityListener {
    private final ProxyCore core;

    /**
     * Creates the listener.
     *
     * @param core the shared proxy logic events are passed to
     */
    public VelocityListener(ProxyCore core) {
        this.core = core;
    }

    /**
     * Passes GravesX messages from backend servers to the core. Messages on the GravesX channel are never
     * forwarded, so players cannot send them to a server.
     *
     * @param event the plugin message
     */
    @Subscribe
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getIdentifier().equals(VelocityPlatform.CHANNEL))
            return;

        event.setResult(PluginMessageEvent.ForwardResult.handled());

        if (!(event.getSource() instanceof ServerConnection connection))
            return;

        core.handleBackend(connection.getServerInfo().getName(), connection.getPlayer().getUniqueId(), event.getData());
    }

    /**
     * Tells the core a player finished connecting to a server.
     *
     * @param event the completed connection
     */
    @Subscribe
    public void onPostConnect(ServerPostConnectEvent event) {
        Player player = event.getPlayer();

        player.getCurrentServer().ifPresent(sc -> core.onPlayerConnected(player.getUniqueId(), sc.getServerInfo().getName()));
    }

    /**
     * Tells the core a player left the proxy.
     *
     * @param event the disconnect
     */
    @Subscribe
    public void onDisconnect(DisconnectEvent event) {
        core.onPlayerQuit(event.getPlayer().getUniqueId());
    }
}
