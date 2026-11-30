package dev.cwhead.GravesXProxy.protocol;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;

/**
 * Wire protocol shared between the GravesX backend plugin and the proxy plugin.
 * Keep this file in sync with dev.cwhead.GravesX.proxy.ProxyProtocol in the GravesX plugin.
 */
public final class Protocol {
    public static final String CHANNEL = "gravesx:proxy";
    public static final int VERSION = 4;
    public static final byte HELLO = 0x01;
    public static final byte GRAVES_UPDATE = 0x02;
    public static final byte NETWORK_REQUEST = 0x04;
    /**
     * Backend -> proxy: every grave of the carrier on other servers (for the /graves list GUI). No payload.
     */
    public static final byte NETWORK_LIST_REQUEST = 0x05;
    /**
     * Backend -> proxy: teleport to one specific grave. UTF server, UUID grave.
     */
    public static final byte TELEPORT_GRAVE_REQUEST = 0x06;
    /**
     * Backend -> proxy: a network teleport was cancelled on arrival, send the carrier back. UTF server.
     */
    public static final byte RETURN_REQUEST = 0x07;
    /**
     * Backend -> proxy: start of a full sync of every grave on the server. long syncId.
     * Followed by one GRAVES_UPDATE per owner with graves.
     */
    public static final byte SYNC_BEGIN = 0x08;
    /**
     * Backend -> proxy: end of a full sync. long syncId, int owners sent. Owners on that server that were not
     * part of the sync no longer have graves there and are removed. Answered with SYNC_COMPLETE.
     */
    public static final byte SYNC_END = 0x09;
    /**
     * Backend -> proxy: "are you there?" (e.g. after /graves reload with players online). Answered with QUERY.
     */
    public static final byte PING = 0x0A;
    /**
     * Proxy -> backend: int version, UTF name of the receiving server (as registered on the proxy),
     * long proxy session id (random per proxy start; a new id tells the server to send a full sync).
     */
    public static final byte QUERY = 0x11;
    /**
     * Proxy -> backend: UUID player, UUID grave, UTF server the teleport started on.
     */
    public static final byte TELEPORT_EXECUTE = 0x12;
    public static final byte NETWORK_RESPONSE = 0x13;
    public static final byte ACK = 0x14;
    /**
     * Proxy -> backend: int servers; per server UTF name, int total, int n, n x GraveSummary.
     */
    public static final byte NETWORK_LIST_RESPONSE = 0x15;
    /**
     * Proxy -> backend: the full sync with this long syncId was stored.
     */
    public static final byte SYNC_COMPLETE = 0x16;

    private Protocol() {}

    public record GraveSummary(UUID id, String world, double x, double y, double z, long created) {
        public void write(DataOutputStream out) throws IOException {
            writeUuid(out, id);
            out.writeUTF(world);
            out.writeDouble(x);
            out.writeDouble(y);
            out.writeDouble(z);
            out.writeLong(created);
        }

        public static GraveSummary read(DataInputStream in) throws IOException {
            return new GraveSummary(readUuid(in), in.readUTF(), in.readDouble(), in.readDouble(), in.readDouble(), in.readLong());
        }
    }

    public static void writeUuid(DataOutputStream out, UUID uuid) throws IOException {
        out.writeLong(uuid.getMostSignificantBits());
        out.writeLong(uuid.getLeastSignificantBits());
    }

    public static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
