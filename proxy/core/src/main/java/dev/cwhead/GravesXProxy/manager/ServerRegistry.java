package dev.cwhead.GravesXProxy.manager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which backend servers are known to run GravesX (they answered the handshake). Saved to servers.txt.
 */
public final class ServerRegistry {
    private final Set<String> installed = ConcurrentHashMap.newKeySet();

    /**
     * Creates an empty registry; {@link #load(Path)} fills it from servers.txt.
     */
    public ServerRegistry() {
    }

    /**
     * Records that a server runs GravesX.
     *
     * @param server the server name, any case
     * @return true if the server was not known to run GravesX before
     */
    public boolean markInstalled(String server) {
        return installed.add(server.toLowerCase(Locale.ROOT));
    }

    /**
     * Checks whether a server is known to run GravesX.
     *
     * @param server the server name, any case
     * @return true if the server answered the GravesX handshake
     */
    public boolean isInstalled(String server) {
        return installed.contains(server.toLowerCase(Locale.ROOT));
    }

    /**
     * Forgets that a server runs GravesX; it is detected again when it next answers.
     *
     * @param server the server name, any case
     */
    public void forget(String server) {
        installed.remove(server.toLowerCase(Locale.ROOT));
    }

    /**
     * Writes the known servers to a file. Errors are ignored; servers are rediscovered when players join.
     *
     * @param file the file to write, usually servers.txt
     */
    public synchronized void save(Path file) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, List.copyOf(installed));
        } catch (IOException ignored) {
            // best effort; rediscovered when players join
        }
    }

    /**
     * Adds the servers listed in a file, if it exists.
     *
     * @param file the file to read, usually servers.txt
     */
    public synchronized void load(Path file) {
        if (Files.notExists(file)) return;
        try {
            installed.addAll(Files.readAllLines(file));
        } catch (IOException ignored) {
            // rediscovered when players join
        }
    }
}
