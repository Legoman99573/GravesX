package dev.cwhead.GravesXCommon.network;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;

/**
 * Wire protocol shared between the GravesX backend plugin and the proxy plugin.
 * Both plugins use this class, so opcodes and payloads are only defined here.
 * Every message is wrapped in a signed {@code SecureChannel} envelope.
 */
public final class Protocol {
    /**
     * Plugin message channel used between the proxy and its servers.
     */
    public static final String CHANNEL = "gravesx:proxy";
    /**
     * Protocol version. The proxy warns when a server reports a different one; use the same GravesX jar everywhere.
     */
    public static final int VERSION = 4;
    /**
     * Backend -> proxy: this server runs GravesX. int protocol version, UTF plugin version.
     */
    public static final byte HELLO = 0x01;
    /**
     * Backend -> proxy: one owner's graves on the server. UUID owner, int total, int n, n x GraveSummary.
     */
    public static final byte GRAVES_UPDATE = 0x02;
    /**
     * Backend -> proxy: {@code /graves network}. UTF server to list graves for, or empty for counts only.
     */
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
    /**
     * Proxy -> backend: answer to NETWORK_REQUEST. UUID player, UTF detail server, int servers; per server UTF name,
     * boolean current, boolean GravesX installed, int count; then int n, n x GraveSummary for the detail server.
     */
    public static final byte NETWORK_RESPONSE = 0x13;
    /**
     * Proxy -> backend: a teleport request was received, so the server stops waiting for an answer. No payload.
     */
    public static final byte ACK = 0x14;
    /**
     * Proxy -> backend: int servers; per server UTF name, int total, int n, n x GraveSummary.
     */
    public static final byte NETWORK_LIST_RESPONSE = 0x15;
    /**
     * Proxy -> backend: the full sync with this long syncId was stored.
     */
    public static final byte SYNC_COMPLETE = 0x16;

    /**
     * Constants only; not instantiated.
     */
    private Protocol() {}

    /**
     * Writes a message payload.
     */
    @FunctionalInterface
    public interface Writer {
        /**
         * Writes the message payload.
         *
         * @param out the message being built
         * @throws IOException if reading or writing fails
         */
        void write(DataOutputStream out) throws IOException;
    }

    /**
     * Builds an unsigned message: the opcode, then the payload.
     *
     * @param op the opcode
     * @param writer writes the payload
     * @return the message bytes
     */
    public static byte[] build(byte op, Writer writer) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(op);
            writer.write(out);

            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * One grave as the proxy stores it: id, world, position and creation time.
     *
     * @param id the grave's UUID
     * @param world the world name on its server
     * @param x death x
     * @param y death y
     * @param z death z
     * @param created creation time in epoch milliseconds
     */
    public record GraveSummary(UUID id, String world, double x, double y, double z, long created) {
        /**
         * Writes this grave into a message.
         *
         * @param out the message being built
         * @throws IOException if reading or writing fails
         */
        public void write(DataOutputStream out) throws IOException {
            writeUuid(out, id);
            out.writeUTF(world);
            out.writeDouble(x);
            out.writeDouble(y);
            out.writeDouble(z);
            out.writeLong(created);
        }

        /**
         * Reads a grave written by {@link #write}.
         *
         * @param in the message being read
         * @return the grave
         * @throws IOException if reading or writing fails
         */
        public static GraveSummary read(DataInputStream in) throws IOException {
            return new GraveSummary(readUuid(in), in.readUTF(), in.readDouble(), in.readDouble(), in.readDouble(), in.readLong());
        }
    }

    /**
     * Writes a UUID as two longs.
     *
     * @param out the message being built
     * @param uuid the UUID to write
     * @throws IOException if reading or writing fails
     */
    public static void writeUuid(DataOutputStream out, UUID uuid) throws IOException {
        out.writeLong(uuid.getMostSignificantBits());
        out.writeLong(uuid.getLeastSignificantBits());
    }

    /**
     * Reads a UUID written by {@link #writeUuid}.
     *
     * @param in the message being read
     * @return the UUID
     * @throws IOException if reading or writing fails
     */
    public static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
