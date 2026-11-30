package dev.cwhead.GravesXProxy.bungee.listener;

import dev.cwhead.GravesXProxy.protocol.Protocol;
import dev.cwhead.GravesXProxy.ProxyCore;
import net.md_5.bungee.api.connection.ProxiedPlayer;
import net.md_5.bungee.api.connection.Server;
import net.md_5.bungee.api.event.PlayerDisconnectEvent;
import net.md_5.bungee.api.event.PluginMessageEvent;
import net.md_5.bungee.api.event.ServerSwitchEvent;
import net.md_5.bungee.api.plugin.Listener;
import net.md_5.bungee.event.EventHandler;

/**
 *  Forwards BungeeCord events to {@link ProxyCore}.
 */
public final class BungeeListener implements Listener {
    private final ProxyCore core;

    /**
     * Creates the listener.
     *
     * @param core the shared proxy logic events are passed to
     */
    public BungeeListener(ProxyCore core) {
        this.core = core;
    }

    /**
     * Passes GravesX messages from backend servers to the core. Messages on the GravesX channel are never
     * forwarded, so players cannot send them to a server.
     *
     * @param event the plugin message
     */
    @EventHandler
    public void onPluginMessage(PluginMessageEvent event) {
        if (!event.getTag().equals(Protocol.CHANNEL))
            return;

        event.setCancelled(true);

        if (!(event.getSender() instanceof Server server))
            return;

        if (!(event.getReceiver() instanceof ProxiedPlayer player))
            return;

        core.handleBackend(server.getInfo().getName(), player.getUniqueId(), event.getData());
    }

    /**
     * Tells the core a player finished connecting to a server.
     *
     * @param event the server switch
     */
    @EventHandler
    public void onSwitch(ServerSwitchEvent event) {
        ProxiedPlayer player = event.getPlayer();

        if (player.getServer() != null) {
            core.onPlayerConnected(player.getUniqueId(), player.getServer().getInfo().getName());
        }
    }

    /**
     * Tells the core a player left the proxy.
     *
     * @param event the disconnect
     */
    @EventHandler
    public void onDisconnect(PlayerDisconnectEvent event) {
        core.onPlayerQuit(event.getPlayer().getUniqueId());
    }
}
