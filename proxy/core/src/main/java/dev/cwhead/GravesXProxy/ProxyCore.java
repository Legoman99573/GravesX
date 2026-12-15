package dev.cwhead.GravesXProxy;

import dev.cwhead.GravesXProxy.protocol.Protocol.GraveSummary;
import dev.cwhead.GravesXProxy.command.ProxyAdminCommand;
import dev.cwhead.GravesXCommon.network.SecureChannel;
import dev.cwhead.GravesXProxy.config.DatabaseConfig;
import dev.cwhead.GravesXProxy.config.KeyFile;
import dev.cwhead.GravesXProxy.config.ProxyConfig;
import dev.cwhead.GravesXProxy.library.ProxyLibraries;
import dev.cwhead.GravesXProxy.manager.ServerRegistry;
import dev.cwhead.GravesXProxy.platform.ProxyPlatform;
import dev.cwhead.GravesXProxy.storage.GraveStore;
import dev.cwhead.GravesXProxy.storage.MemoryGraveStore;
import dev.cwhead.GravesXProxy.storage.SqlDialect;
import dev.cwhead.GravesXProxy.storage.SqlGraveStore;
import dev.cwhead.GravesXProxy.protocol.Protocol;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Platform-independent proxy logic: server registry, grave tracking, cross-server teleports.
 */
public final class ProxyCore {
    /**
     * A cross-server teleport waiting for the player to arrive on {@code server}.
     *
     * @param server the server the player is being sent to
     * @param grave UUID of the grave to teleport to
     * @param origin the server the teleport started on, or empty if unknown
     * @param expiresAt when the teleport stops being valid, in epoch milliseconds
     */
    private record Pending(String server, UUID grave, String origin, long expiresAt) {}

    /**
     * Store work that may throw; runs on the store thread.
     */
    private interface StoreTask {
        /**
         * Does the store work.
         *
         * @throws Exception if the store work fails; it is logged
         */
        void run() throws Exception;
    }

    private static final int DETAIL_LIMIT = 100;
    private static final int TELEPORT_LIMIT = 512;

    private final ProxyPlatform platform;
    private final Path dataDir;
    private final ProxyLibraries libraries;
    private final ServerRegistry registry = new ServerRegistry();
    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean saveQueued = new AtomicBoolean();
    private final ProxyAdminCommand adminCommand;

    /**
     * All store access (possibly slow database calls) happens on this single thread.
     */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "GravesX-Store");
        t.setDaemon(true);
        return t;
    });

    private volatile ProxyConfig config;
    private volatile GraveStore store;
    private volatile DatabaseConfig storeConfig;
    /**
     * Signs/verifies every GravesX message. Null when proxy-key.txt could not be loaded: then nothing is sent
     * or accepted.
     */
    private volatile SecureChannel channel;
    private volatile String keyFingerprint;
    private final Map<String, Long> lastRejectWarning = new ConcurrentHashMap<>();

    /**
     * Random per proxy start. Servers that see a new id send a full sync, so it does not matter whether the
     * proxy or a server started first.
     */
    private final long sessionId = new java.security.SecureRandom().nextLong();

    /**
     * A full sync in progress from one server: its id and the owners received so far.
     *
     * @param id the id the server chose for this sync
     * @param owners the owners received so far
     */
    private record SyncState(long id, Set<UUID> owners) {}

    /**
     * Lower-case server name -> full sync in progress.
     */
    private final Map<String, SyncState> syncs = new ConcurrentHashMap<>();

    /**
     * Creates the proxy logic: loads the server registry, config.yml, proxy-key.txt and the grave store.
     *
     * @param platform the proxy platform (Velocity or BungeeCord)
     * @param dataDir the plugin's data folder
     * @param libraries downloads snakeyaml and the JDBC driver when needed
     */
    public ProxyCore(ProxyPlatform platform, Path dataDir, ProxyLibraries libraries) {
        this.platform = platform;
        this.dataDir = dataDir;
        this.libraries = libraries;
        libraries.loadYaml();
        this.adminCommand = new ProxyAdminCommand(this, platform);
        registry.load(dataDir.resolve("servers.txt"));
        reload();
    }

    /**
     * Reloads config.yml, the network key and, if its settings changed, the grave store.
     */
    public void reload() {
        try {
            config = ProxyConfig.load(dataDir, platform::info);
        } catch (IOException e) {
            platform.warn("Could not load config.yml, using defaults: " + e.getMessage());
            if (config == null) {
                config = new ProxyConfig();
            }
        }
        loadKey();
        openStore();
    }

    /**
     * Loads proxy-key.txt (generating it on first start). The key is never logged, only its fingerprint.
     */
    private void loadKey() {
        try {
            KeyFile.Result result = KeyFile.loadOrCreate(dataDir);
            String fingerprint = result.key().fingerprint();

            if (result.generated()) {
                platform.info("Generated a new network key in " + KeyFile.FILE_NAME + " (fingerprint " + fingerprint
                        + "). Copy it into settings.integration.proxy.key on every backend server.");
            } else if (!fingerprint.equals(keyFingerprint)) {
                platform.info("Network key loaded (fingerprint " + fingerprint + ").");
            }

            if (!fingerprint.equals(keyFingerprint)) {
                channel = new SecureChannel(result.key());
                keyFingerprint = fingerprint;
            }
        } catch (IOException | IllegalArgumentException e) {
            channel = null;
            keyFingerprint = null;
            platform.warn("GravesX network messages are DISABLED: could not load " + KeyFile.FILE_NAME + " (" + e.getMessage()
                    + "). Fix or delete the file and run /gravesproxy reload.");
        }
    }

    /**
     * Signs a message and sends it to the server the player is on. Nothing is sent without a network key.
     *
     * @param player UUID of the player whose server should receive it
     * @param body the unsigned message (opcode and payload)
     */
    private void sendToBackend(UUID player, byte[] body) {
        SecureChannel ch = channel;
        if (ch == null)
            return;

        platform.sendToBackend(player, ch.seal(SecureChannel.Direction.TO_SERVER, player, body));
    }

    /**
     * Gets the fingerprint of the loaded network key.
     *
     * @return the fingerprint, or null if no key is loaded
     */
    public String keyFingerprint() {
        return keyFingerprint;
    }

    /**
     *  (Re)opens the grave store when the database settings changed.
     */
    private synchronized void openStore() {
        DatabaseConfig wanted = config.database();
        if (store != null && wanted.equals(storeConfig)) {
            return;
        }

        if (store != null) {
            store.save();
            store.close();
        }

        storeConfig = wanted;
        if (wanted.enabled()) {
            try {
                SqlDialect dialect = SqlDialect.parse(wanted.type());

                if (dialect != null) {
                    libraries.loadDriver(dialect);
                }

                store = new SqlGraveStore(wanted);
                platform.info("Using global grave database: " + store.describe());
                return;
            } catch (Exception e) {
                platform.warn("Could not use the global database (" + e.getMessage() + "). Falling back to the per-proxy file store until /gravesproxy reload.");
            }
        }
        store = new MemoryGraveStore(dataDir.resolve("graves.txt"));
    }

    /**
     * Finishes pending store work and saves everything.
     */
    public void shutdown() {
        executor.shutdown();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        registry.save(dataDir.resolve("servers.txt"));
        if (store != null) {
            store.save();
            store.close();
        }
    }

    /**
     * Whether proxy messages should be parsed as MiniMessage.
     *
     * @return true if MiniMessage is enabled in the config
     */
    public boolean isMiniMessage() {
        return config.miniMessage();
    }

    /**
     * Checks whether GravesX should ignore a server (servers.exclude in the config).
     *
     * @param server the server name, any case
     * @return true if the server is excluded
     */
    public boolean isExcluded(String server) {
        return config.isExcluded(server);
    }

    /**
     * Checks whether players see a server: it is not excluded, and has GravesX when servers without it are hidden.
     *
     * @param server the server name
     * @return true if the server is shown
     */
    private boolean isVisible(String server) {
        if (isExcluded(server))
            return false;

        return !config.ignoreWithoutGravesX() || registry.isInstalled(server);
    }

    /**
     * Finds a server by name, ignoring case.
     *
     * @param name the name the player typed
     * @return the server name in the proxy's spelling, or null if there is no such server
     */
    private String resolveServer(String name) {
        for (String s : platform.serverNames()) {
            if (s.equalsIgnoreCase(name)) return s;
        }

        return null;
    }

    /**
     * Runs store work on the store thread and logs it if it fails.
     *
     * @param what what the task does, for the log
     * @param task the store work
     */
    private void async(String what, StoreTask task) {
        executor.execute(() -> {
            try {
                task.run();
            } catch (Exception e) {
                platform.warn("GravesX store error while " + what + ": " + e);
            }
        });
    }

    /**
     * Called after a player has connected to a backend server: introduces the proxy to that server
     * and, if a teleport to it is pending, tells it to teleport the player.
     *
     * @param player UUID of the player
     * @param server the server they connected to
     */
    public void onPlayerConnected(UUID player, String server) {
        if (!isExcluded(server)) {
            platform.runLater(() -> sendToBackend(player, queryPacket(server)), config.postConnectDelayMillis());
        }

        Pending p = pending.get(player);
        if (p != null && p.server().equalsIgnoreCase(server)) {
            pending.remove(player);

            if (System.currentTimeMillis() <= p.expiresAt()) {
                platform.runLater(() -> sendToBackend(player, executePacket(player, p.grave(), p.origin())), config.postConnectDelayMillis());
            }
        }
    }

    /**
     * Drops the player's pending teleport when they leave the proxy.
     *
     * @param player UUID of the player
     */
    public void onPlayerQuit(UUID player) {
        pending.remove(player);
    }

    /**
     * Handles a plugin message that came from a backend server.
     *
     * @param server name of the backend that sent it (as registered on the proxy)
     * @param carrier the player whose connection carried the message
     * @param envelope the signed message; unsigned or invalid messages are rejected
     */
    public void handleBackend(String server, UUID carrier, byte[] envelope) {
        SecureChannel ch = channel;
        if (ch == null)
            return;

        byte[] data;
        try {
            data = ch.open(SecureChannel.Direction.TO_PROXY, carrier, envelope);
        } catch (SecurityException e) {
            long now = System.currentTimeMillis();
            Long last = lastRejectWarning.get(server);
            if (last == null || now - last > 60_000L) {
                lastRejectWarning.put(server, now);
                platform.warn("Rejected a GravesX message from '" + server + "': " + e.getMessage()
                        + ". Make sure settings.integration.proxy.key on that server matches " + KeyFile.FILE_NAME
                        + " (fingerprint " + keyFingerprint + ").");
            }
            return;
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(data))) {
            byte op = in.readByte();
            switch (op) {
                case Protocol.HELLO -> {
                    int version = in.readInt();
                    String gravesVersion = in.readUTF();

                    if (isExcluded(server))
                        return;

                    if (registry.markInstalled(server)) {
                        platform.info("Detected GravesX " + gravesVersion + " on server '" + server + "'.");
                        queueSave();
                    }

                    if (version != Protocol.VERSION) {
                        platform.warn("Server '" + server + "' speaks GravesX proxy protocol v" + version + " but this proxy speaks v" + Protocol.VERSION + ". Use the same GravesX jar everywhere.");
                    }
                }

                case Protocol.GRAVES_UPDATE -> handleGravesUpdate(server, in);

                case Protocol.NETWORK_REQUEST -> handleNetworkRequest(carrier, in.readUTF());

                case Protocol.NETWORK_LIST_REQUEST -> handleNetworkListRequest(carrier);

                case Protocol.TELEPORT_GRAVE_REQUEST -> handleTeleportGraveRequest(carrier, in.readUTF(), Protocol.readUuid(in));

                case Protocol.RETURN_REQUEST -> handleReturnRequest(carrier, in.readUTF());

                case Protocol.PING -> {
                    if (!isExcluded(server)) sendToBackend(carrier, queryPacket(server));
                }

                case Protocol.SYNC_BEGIN -> {
                    long id = in.readLong();
                    if (!isExcluded(server)) {
                        syncs.put(server.toLowerCase(Locale.ROOT), new SyncState(id, ConcurrentHashMap.newKeySet()));
                    }
                }

                case Protocol.SYNC_END -> handleSyncEnd(server, carrier, in.readLong(), in.readInt());

                default -> { }
            }
        } catch (IOException | RuntimeException e) {
            platform.warn("Ignoring malformed GravesX message from '" + server + "': " + e);
        }
    }

    /**
     * Stores one owner's graves as reported by a server, and counts the owner towards a running full sync.
     *
     * @param server the server that sent the update
     * @param in the rest of the GRAVES_UPDATE message
     * @throws IOException if reading or writing fails
     */
    private void handleGravesUpdate(String server, DataInputStream in) throws IOException {
        UUID owner = Protocol.readUuid(in);
        in.readInt();

        int n = in.readInt();
        List<GraveSummary> list = new ArrayList<>(Math.min(n, TELEPORT_LIMIT));

        for (int i = 0; i < n; i++) {
            GraveSummary g = GraveSummary.read(in);
            if (i < TELEPORT_LIMIT) list.add(g);
        }

        if (isExcluded(server))
            return;

        if (registry.markInstalled(server)) {
            queueSave();
        }

        SyncState sync = syncs.get(server.toLowerCase(Locale.ROOT));
        if (sync != null) {
            sync.owners().add(owner);
        }

        async("saving graves of " + owner + " on " + server, () -> store.replaceOwner(server, owner, list));
        queueSave();
    }

    /**
     * Answers /graves network: grave counts per server, plus one server's graves if asked.
     *
     * @param player UUID of the player who ran the command
     * @param detailServer server to list graves for, or empty for counts only
     */
    private void handleNetworkRequest(UUID player, String detailServer) {
        String current = platform.currentServer(player);
        String detail = detailServer.isEmpty() ? null : resolveServer(detailServer);

        List<String> shown = new ArrayList<>();
        for (String s : platform.serverNames()) {
            if (isVisible(s)) shown.add(s);
        }
        shown.sort(String.CASE_INSENSITIVE_ORDER);

        async("reading graves of " + player, () -> {
            Map<String, Integer> counts = store.counts(player);
            List<GraveSummary> detailList = (detail != null && isVisible(detail)) ? store.graves(player, detail, DETAIL_LIMIT) : List.of();

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(Protocol.NETWORK_RESPONSE);

            Protocol.writeUuid(out, player);
            out.writeUTF(detail == null ? "" : detail);
            out.writeInt(shown.size());

            for (String s : shown) {
                out.writeUTF(s);
                out.writeBoolean(s.equalsIgnoreCase(current));
                out.writeBoolean(registry.isInstalled(s));
                out.writeInt(counts.getOrDefault(s.toLowerCase(Locale.ROOT), 0));
            }

            out.writeInt(detailList.size());
            for (GraveSummary g : detailList) {
                g.write(out);
            }

            sendToBackend(player, bytes.toByteArray());
        });
    }

    /**
     * End of a full sync: drop graves of owners the server no longer reported, then confirm to the server.
     * An incomplete sync (fewer owners than announced, e.g. the carrier left mid-sync) is not confirmed,
     * so the server sends it again.
     *
     * @param server the server that sent the sync
     * @param carrier UUID of the player whose connection carried it; the confirmation goes back the same way
     * @param id the sync id from SYNC_BEGIN
     * @param expectedOwners how many owners the server says it sent
     */
    private void handleSyncEnd(String server, UUID carrier, long id, int expectedOwners) {
        String key = server.toLowerCase(Locale.ROOT);
        SyncState sync = syncs.get(key);
        if (sync == null || sync.id() != id)
            return;
        syncs.remove(key, sync);

        Set<UUID> owners = Set.copyOf(sync.owners());
        if (owners.size() < expectedOwners) {
            platform.warn("Incomplete grave sync from '" + server + "' (" + owners.size() + " of " + expectedOwners
                    + " players); the server will retry.");
            return;
        }

        async("pruning graves on " + server, () -> store.retainOwners(server, owners));
        queueSave();
        platform.info("Full grave sync from '" + server + "': " + expectedOwners + " player(s) with graves.");
        sendToBackend(carrier, simple(Protocol.SYNC_COMPLETE, out -> out.writeLong(id)));
    }

    /**
     * Builds the QUERY message that tells a server its name and this proxy's session id.
     *
     * @param server the name of the server receiving it
     * @return the unsigned QUERY message
     */
    private byte[] queryPacket(String server) {
        return simple(Protocol.QUERY, out -> {
            out.writeInt(Protocol.VERSION);
            out.writeUTF(server);
            out.writeLong(sessionId);
        });
    }

    /**
     * Every grave the player has on other GravesX servers, for the backend's /graves list GUI.
     * The player's current server is left out because the backend already shows its own graves.
     *
     * @param player UUID of the player who opened the list
     */
    private void handleNetworkListRequest(UUID player) {
        String current = platform.currentServer(player);

        List<String> shown = new ArrayList<>();
        for (String s : platform.serverNames()) {
            if (isVisible(s) && registry.isInstalled(s) && !s.equalsIgnoreCase(current)) shown.add(s);
        }
        shown.sort(String.CASE_INSENSITIVE_ORDER);

        async("listing network graves of " + player, () -> {
            Map<String, Integer> counts = store.counts(player);

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(Protocol.NETWORK_LIST_RESPONSE);

            List<String> withGraves = new ArrayList<>();
            for (String s : shown) {
                if (counts.getOrDefault(s.toLowerCase(Locale.ROOT), 0) > 0) withGraves.add(s);
            }

            out.writeInt(withGraves.size());
            for (String s : withGraves) {
                List<GraveSummary> graves = store.graves(player, s, DETAIL_LIMIT);
                out.writeUTF(s);
                out.writeInt(counts.getOrDefault(s.toLowerCase(Locale.ROOT), 0));
                out.writeInt(graves.size());
                for (GraveSummary g : graves) {
                    g.write(out);
                }
            }

            sendToBackend(player, bytes.toByteArray());
        });
    }

    /**
     * Teleports the player to one of their graves, identified by its UUID, on the requested server.
     *
     * @param player UUID of the player
     * @param requested the server the grave is on, any case
     * @param graveId UUID of the grave
     */
    private void handleTeleportGraveRequest(UUID player, String requested, UUID graveId) {
        sendToBackend(player, simple(Protocol.ACK, out -> { }));

        String target = resolveServer(requested);
        if (target == null) {
            platform.message(player, config.message("unknown-server", "server", requested));
            return;
        }

        if (isExcluded(target)) {
            platform.message(player, config.message("excluded-server", "server", target));
            return;
        }

        if (!registry.isInstalled(target)) {
            platform.message(player, config.message("not-installed", "server", target));
            return;
        }

        async("looking up graves of " + player, () -> {
            List<GraveSummary> graves = store.graves(player, target, TELEPORT_LIMIT);
            if (graves.isEmpty()) {
                platform.message(player, config.message("no-graves", "server", target));
                return;
            }

            if (graves.stream().noneMatch(g -> g.id().equals(graveId))) {
                platform.message(player, config.message("grave-gone", "server", target));
                return;
            }
            UUID grave = graveId;

            String current = platform.currentServer(player);
            if (current != null && current.equalsIgnoreCase(target)) {
                sendToBackend(player, executePacket(player, grave, current));
                return;
            }

            pending.put(player, new Pending(target, grave, current == null ? "" : current,
                    System.currentTimeMillis() + config.teleportTimeoutMillis()));
            platform.message(player, config.message("teleporting", "server", target));
            platform.connect(player, target, ok -> {
                if (!ok) {
                    pending.remove(player);
                    platform.message(player, config.message("connect-failed", "server", target));
                }
            });
        });
    }

    /**
     * The destination cancelled a network teleport (GraveNetworkTeleportEvent / GraveNetworkPostTeleportEvent):
     * send the player back to the server the teleport started on.
     *
     * @param player UUID of the player
     * @param requested the server the teleport started on
     */
    private void handleReturnRequest(UUID player, String requested) {
        String target = resolveServer(requested);
        if (target == null || isExcluded(target))
            return;

        String current = platform.currentServer(player);
        if (current != null && current.equalsIgnoreCase(target))
            return;

        platform.connect(player, target, ok -> {
            if (!ok) {
                platform.message(player, config.message("connect-failed", "server", target));
            }
        });
    }

    /**
     * Runs {@code /gravesproxy}.
     *
     * @param admin whether the sender has the {@code gravesx.proxy.admin} permission
     * @param args the command arguments
     * @return the lines to send to the sender, with {@code &} colour codes
     */
    public List<String> command(boolean admin, String[] args) {
        return adminCommand.run(admin, args);
    }

    /**
     * Suggests completions for {@code /gravesproxy}.
     *
     * @param args the arguments typed so far
     * @return the suggestions
     */
    public List<String> tabComplete(String[] args) {
        return adminCommand.tabComplete(args);
    }

    /**
     * Gets the loaded config.
     *
     * @return the current settings
     */
    public ProxyConfig config() {
        return config;
    }

    /**
     * Gets the servers known to run GravesX.
     *
     * @return the server registry
     */
    public ServerRegistry registry() {
        return registry;
    }

    /**
     * Describes where graves are stored, for {@code /gravesproxy}.
     *
     * @return the store description, or {@code none}
     */
    public String storeDescription() {
        return store == null ? "none" : store.describe();
    }

    /**
     * Forgets that a server runs GravesX and deletes its stored graves.
     *
     * @param server the server name
     */
    public void forgetServer(String server) {
        registry.forget(server);
        queueSave();
        async("forgetting server " + server, () -> store.forgetServer(server));
    }

    /**
     * Writes a message payload.
     */
    private interface Writer {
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
     * @param op the opcode from {@link Protocol}
     * @param writer writes the payload
     * @return the message bytes
     */
    private static byte[] simple(byte op, Writer writer) {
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
     * Builds the TELEPORT_EXECUTE message that tells the grave's server to teleport the player.
     *
     * @param player UUID of the player
     * @param grave UUID of the grave
     * @param origin the server the teleport started on
     * @return the unsigned message
     */
    private static byte[] executePacket(UUID player, UUID grave, String origin) {
        return simple(Protocol.TELEPORT_EXECUTE, out -> {
            Protocol.writeUuid(out, player);
            Protocol.writeUuid(out, grave);
            out.writeUTF(origin);
        });
    }

    /**
     * Saves the server registry and grave store a few seconds later; calls in between are merged.
     */
    void queueSave() {
        if (saveQueued.compareAndSet(false, true)) {
            platform.runLater(() -> {
                saveQueued.set(false);
                registry.save(dataDir.resolve("servers.txt"));
                async("saving", () -> store.save());
            }, 5_000L);
        }
    }
}
