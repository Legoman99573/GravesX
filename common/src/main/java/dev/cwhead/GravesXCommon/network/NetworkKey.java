package dev.cwhead.GravesXCommon.network;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;

/**
 * Shared secret that authenticates GravesX messages between the proxy and its backend servers.
 * <p>
 * Text format: {@code gxk1_} followed by 256 random bits as unpadded base64url (43 characters). The prefix
 * versions the format so it can change later and makes a pasted key easy to recognise.
 * </p>
 */
public final class NetworkKey {
    public static final String PREFIX = "gxk1_";
    private static final int KEY_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final byte[] secret;

    /**
     * Wraps raw key bytes.
     *
     * @param secret the 32 key bytes
     */
    private NetworkKey(byte[] secret) {
        this.secret = secret;
    }

    /**
     * Generates a new random key.
     *
     * @return a key made of 256 random bits
     */
    public static NetworkKey generate() {
        byte[] bytes = new byte[KEY_BYTES];
        RANDOM.nextBytes(bytes);
        return new NetworkKey(bytes);
    }

    /**
     * Parses a key in {@code gxk1_...} form.
     *
     * @param text the key; surrounding whitespace is ignored
     * @return the key
     * @throws IllegalArgumentException if the text is not a valid key (the message never contains the key)
     */
    public static NetworkKey parse(String text) {
        if (text == null || text.isBlank())
            throw new IllegalArgumentException("no key set");

        String trimmed = text.trim();
        if (!trimmed.startsWith(PREFIX))
            throw new IllegalArgumentException("key must start with " + PREFIX);

        byte[] bytes;
        try {
            bytes = Base64.getUrlDecoder().decode(trimmed.substring(PREFIX.length()));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("key is not valid base64url");
        }

        if (bytes.length != KEY_BYTES)
            throw new IllegalArgumentException("key must be " + KEY_BYTES + " bytes, got " + bytes.length);

        return new NetworkKey(bytes);
    }

    /**
     * The key in {@code gxk1_...} form, for writing to proxy-key.txt.
     *
     * @return the key as {@code gxk1_} followed by unpadded base64url
     */
    public String encode() {
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
    }

    /**
     * Short, non-secret identifier (first 8 hex chars of SHA-256 of the key) so admins can check in logs
     * that the proxy and a server use the same key without printing the key.
     *
     * @return 8 lower-case hex characters
     */
    public String fingerprint() {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(
                    ("gravesx-key-fingerprint:" + encode()).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 4; i++) sb.append(String.format(Locale.ROOT, "%02x", digest[i]));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * Gets a copy of the raw key bytes.
     *
     * @return the 32 key bytes
     */
    byte[] secret() {
        return Arrays.copyOf(secret, secret.length);
    }

    /**
     * Describes the key by its fingerprint only, so it is safe to log.
     *
     * @return {@code NetworkKey[<fingerprint>]}
     */
    @Override
    public String toString() {
        return "NetworkKey[" + fingerprint() + "]";
    }
}
