package dev.cwhead.GravesX.proxy;

import java.util.UUID;

/**
 * A grave the player owns on another server of the proxy network, as reported by the GravesX proxy.
 * Graves are identified by their UUID everywhere on the network.
 *
 * @param server  proxy name of the server the grave is on
 * @param id      the grave's UUID
 * @param world   world name on that server
 * @param x       death x
 * @param y       death y
 * @param z       death z
 * @param created creation time in epoch millis
 */
public record NetworkGrave(String server, UUID id, String world, double x, double y, double z, long created) {
}
