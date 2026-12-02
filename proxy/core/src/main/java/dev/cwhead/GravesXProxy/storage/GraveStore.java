package dev.cwhead.GravesXProxy.storage;

import dev.cwhead.GravesXProxy.protocol.Protocol.GraveSummary;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Network-wide record of graves, keyed by server + grave (worlds are only a property of a grave, so the same
 * world name may exist on several servers). Implementations may block; callers use a background thread.
 * Server names are compared case-insensitively.
 */
public interface GraveStore {
    /**
     * Replaces everything known about one owner's graves on one server with this snapshot.
     *
     * @param server the server the graves are on
     * @param owner UUID of the grave owner
     * @param graves the owner's graves on that server; empty removes them all
     * @throws Exception if the store cannot be read or written
     */
    void replaceOwner(String server, UUID owner, List<GraveSummary> graves) throws Exception;

    /**
     *  Grave count per server (lower-case server name -> count) for an owner.
     *
     * @param owner UUID of the grave owner
     * @return lower-case server name to number of graves; servers without graves are left out
     * @throws Exception if the store cannot be read or written
     */
    Map<String, Integer> counts(UUID owner) throws Exception;

    /**
     * Newest-first graves of an owner on one server.
     *
     * @param owner UUID of the grave owner
     * @param server the server name
     * @param limit the maximum number of graves to return
     * @return the graves, newest first
     * @throws Exception if the store cannot be read or written
     */
    List<GraveSummary> graves(UUID owner, String server, int limit) throws Exception;

    /**
     * After a full sync from a server: removes that server's graves of every owner not in {@code owners}.
     *
     * @param server the server that sent the full sync
     * @param owners the owners it reported
     * @throws Exception if the store cannot be read or written
     */
    void retainOwners(String server, Set<UUID> owners) throws Exception;

    /**
     * Removes all graves recorded for a server.
     *
     * @param server the server name
     * @throws Exception if the store cannot be read or written
     */
    void forgetServer(String server) throws Exception;

    /**
     *  Persists to disk where the store is file based.
     */
    default void save() {}

    /**
     * Releases resources such as the database connection.
     */
    default void close() {}

    /**
     * Short human-readable description for /gravesproxy status.
     *
     * @return the description, e.g. the database type and host
     */
    String describe();
}
