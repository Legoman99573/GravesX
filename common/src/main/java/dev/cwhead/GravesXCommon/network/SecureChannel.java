package dev.cwhead.GravesXCommon.network;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Signs and verifies GravesX proxy messages with HMAC-SHA256 over a shared {@link NetworkKey}.
 */
public final class SecureChannel {

    /**
     * Which way a message travels. Part of the MAC so messages cannot be reflected.
     */
    public enum Direction {
        /**
         * Server to proxy.
         */
        TO_PROXY((byte) 1),
        /**
         * Proxy to server.
         */
        TO_SERVER((byte) 2);

        private final byte id;

        /**
         * Creates a direction.
         *
         * @param id the direction's byte in the MAC
         */
        Direction(byte id) {
            this.id = id;
        }
    }

    private static final byte ENVELOPE_VERSION = 1;
    private static final byte[] DOMAIN = "GravesX-network-v1".getBytes(StandardCharsets.UTF_8);
    private static final int MAC_BYTES = 32;
    private static final int MAX_BODY = 1 << 20;

    /**
     * How far a message's timestamp may be from this machine's clock. Allows for small clock differences
     * between the proxy and backends.
     */
    public static final long MAX_SKEW_MILLIS = 60_000L;

    private static final SecureRandom RANDOM = new SecureRandom();

    private final SecretKeySpec macKey;
    private final Map<Long, Long> seenNonces = new ConcurrentHashMap<>();

    /**
     * Creates a channel that signs and verifies messages.
     *
     * @param key the network key shared by the proxy and its servers
     */
    public SecureChannel(NetworkKey key) {
        this.macKey = new SecretKeySpec(key.secret(), "HmacSHA256");
    }

    /**
     * Wraps a message body in a signed envelope.
     *
     * @param direction which way the message travels
     * @param carrier UUID of the player whose connection carries the message
     * @param body the unsigned message (opcode and payload)
     * @return the signed envelope to send
     */
    public byte[] seal(Direction direction, UUID carrier, byte[] body) {
        long timestamp = System.currentTimeMillis();
        long nonce = RANDOM.nextLong();

        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(body.length + 64);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(ENVELOPE_VERSION);
            out.writeLong(timestamp);
            out.writeLong(nonce);
            out.writeInt(body.length);
            out.write(body);
            out.write(mac(direction, carrier, timestamp, nonce, body));
            return bytes.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Verifies an envelope and returns its body.
     *
     * @param direction which way the message is expected to travel
     * @param carrier UUID of the player whose connection carried the message
     * @param envelope the signed envelope as received
     * @return the message body (opcode and payload)
     * @throws SecurityException if the message is malformed, too old/new, replayed or not signed with our key
     */
    public byte[] open(Direction direction, UUID carrier, byte[] envelope) {
        long timestamp;
        long nonce;
        byte[] body;
        byte[] mac = new byte[MAC_BYTES];

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(envelope))) {
            if (in.readByte() != ENVELOPE_VERSION)
                throw new SecurityException("unknown envelope version (unsigned or outdated GravesX?)");

            timestamp = in.readLong();
            nonce = in.readLong();
            int length = in.readInt();
            if (length < 0 || length > MAX_BODY)
                throw new SecurityException("bad body length");

            body = new byte[length];
            in.readFully(body);
            in.readFully(mac);
            if (in.available() > 0)
                throw new SecurityException("trailing data");
        } catch (IOException e) {
            throw new SecurityException("malformed envelope");
        }

        if (!MessageDigest.isEqual(mac, mac(direction, carrier, timestamp, nonce, body)))
            throw new SecurityException("bad signature (network keys differ?)");

        long now = System.currentTimeMillis();
        if (Math.abs(now - timestamp) > MAX_SKEW_MILLIS)
            throw new SecurityException("message timestamp outside the allowed window (clocks out of sync?)");

        if (seenNonces.putIfAbsent(nonce, timestamp + MAX_SKEW_MILLIS) != null)
            throw new SecurityException("replayed message");

        purgeNonces(now);
        return body;
    }

    /**
     * Removes nonces older than the allowed window once the cache has grown large.
     *
     * @param now the current time in epoch milliseconds
     */
    private void purgeNonces(long now) {
        if (seenNonces.size() < 4096)
            return;

        // Anything older than the window is rejected by its timestamp anyway.
        for (Iterator<Map.Entry<Long, Long>> it = seenNonces.entrySet().iterator(); it.hasNext(); ) {
            if (it.next().getValue() < now - MAX_SKEW_MILLIS) it.remove();
        }
    }

    /**
     * Computes the HMAC-SHA256 of a message.
     *
     * @param direction which way the message travels
     * @param carrier UUID of the player whose connection carries it
     * @param timestamp when it was sealed, in epoch milliseconds
     * @param nonce the random number that makes it unique
     * @param body the unsigned message
     * @return the 32-byte MAC
     */
    private byte[] mac(Direction direction, UUID carrier, long timestamp, long nonce, byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(macKey);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(body.length + 64);
            DataOutputStream out = new DataOutputStream(bytes);
            out.write(DOMAIN);
            out.writeByte(direction.id);
            out.writeLong(carrier.getMostSignificantBits());
            out.writeLong(carrier.getLeastSignificantBits());
            out.writeLong(timestamp);
            out.writeLong(nonce);
            out.writeInt(body.length);
            out.write(body);
            return mac.doFinal(bytes.toByteArray());
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
