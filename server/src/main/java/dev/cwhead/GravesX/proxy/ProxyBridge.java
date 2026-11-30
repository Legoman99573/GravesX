package dev.cwhead.GravesX.proxy;

import com.ranull.graves.Graves;
import com.ranull.graves.data.LocationData;
import com.ranull.graves.integration.MiniMessage;
import com.ranull.graves.type.Grave;
import com.ranull.graves.util.StringUtil;
import dev.cwhead.GravesX.compatibility.CompatibilityTeleport;
import dev.cwhead.GravesX.event.GraveNetworkPostTeleportEvent;
import dev.cwhead.GravesX.event.GraveNetworkPreTeleportEvent;
import dev.cwhead.GravesX.event.GraveNetworkTeleportEvent;
import dev.cwhead.GravesX.manager.SchedulerManager;
import dev.cwhead.GravesXCommon.network.NetworkKey;
import dev.cwhead.GravesXCommon.network.SecureChannel;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Bridge between GravesX and the GravesX Velocity/BungeeCord proxy plugin.
 */
public class ProxyBridge implements PluginMessageListener {
    public static final String CHANNEL = "gravesx:proxy";
    public static final int PROTOCOL_VERSION = 4;
    private static final byte HELLO = 0x01;
    private static final byte GRAVES_UPDATE = 0x02;
    private static final byte NETWORK_REQUEST = 0x04;
    private static final byte NETWORK_LIST_REQUEST = 0x05;
    private static final byte TELEPORT_GRAVE_REQUEST = 0x06;
    private static final byte RETURN_REQUEST = 0x07;
    private static final byte SYNC_BEGIN = 0x08;
    private static final byte SYNC_END = 0x09;
    private static final byte PING = 0x0A;
    private static final byte SYNC_COMPLETE = 0x16;
    private static final byte QUERY = 0x11;
    private static final byte TELEPORT_EXECUTE = 0x12;
    private static final byte NETWORK_RESPONSE = 0x13;
    private static final byte ACK = 0x14;
    private static final byte NETWORK_LIST_RESPONSE = 0x15;

    /**
     * How long the grave list GUI waits for the proxy before opening with local graves only.
     */
    private static final long LIST_TIMEOUT_TICKS = 30L;

    /**
     * A pending grave list request and what to do with the answer.
     *
     * @param token unique id, so a late answer cannot complete a newer request
     * @param callback receives the graves, or an empty list on timeout
     */
    private record ListRequest(long token, Consumer<List<NetworkGrave>> callback) {}


    private final Graves plugin;
    private final Map<UUID, Integer> lastFingerprint = new ConcurrentHashMap<>();
    private final Set<UUID> dirty = ConcurrentHashMap.newKeySet();
    private final Set<UUID> pending = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Long> awaiting = new ConcurrentHashMap<>();
    private final Map<UUID, ListRequest> listRequests = new ConcurrentHashMap<>();
    /**
     * Running network teleport countdowns; the value stops the countdown and removes its boss bar.
     */
    private final Map<UUID, Runnable> warmups = new ConcurrentHashMap<>();
    /**
     * This server's name on the proxy, as told by the proxy's QUERY. Null until the proxy has spoken.
     */
    private volatile String serverName;
    /**
     * Signs/verifies messages with settings.integration.proxy.key. Set before {@link #enabled} becomes true.
     */
    private volatile SecureChannel channel;
    private volatile long lastRejectWarning;
    private final AtomicLong tokens = new AtomicLong();
    private volatile boolean enabled;
    /**
     * Set once a GravesX proxy has sent us anything, i.e. this server really is part of a GravesX network.
     */
    private volatile boolean proxyDetected;

    // Full sync of every grave on this server (see startFullSync).
    private static final java.security.SecureRandom SYNC_IDS = new java.security.SecureRandom();
    private static final int SYNC_OWNERS_PER_TICK = 25;
    private static final long SYNC_CONFIRM_TIMEOUT_TICKS = 200L;
    /**
     * Set on the first tick after startup, once every grave is loaded.
     */
    private volatile boolean startupComplete;
    /**
     * True until the proxy confirms a full sync for its current session.
     */
    private volatile boolean fullSyncNeeded = true;
    private volatile boolean syncInProgress;
    private volatile long pendingSyncId;
    private volatile boolean hasProxySession;
    private volatile long proxySession;

    /**
     * Creates the bridge. It does nothing until {@link #enable()} is called.
     *
     * @param plugin the GravesX plugin
     */
    public ProxyBridge(Graves plugin) {
        this.plugin = plugin;
    }

    /**
     * Starts the bridge if settings.integration.proxy.key holds a valid key: registers the plugin message
     * channel, schedules the periodic sync and queues a full sync for when startup completes. Logs a warning
     * and stays off if the key is missing or invalid.
     */
    public void enable() {
        if (enabled)
            return;

        String keyText = plugin.getConfig().getString("settings.integration.proxy.key", "");
        NetworkKey key;
        try {
            key = NetworkKey.parse(keyText);
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("Proxy support is enabled but settings.integration.proxy.key is not valid ("
                    + e.getMessage() + "). Copy the key from plugins/GravesX/proxy-key.txt on your proxy into"
                    + " config.yml and run /graves reload. Network features stay off until then.");
            return;
        }
        channel = new SecureChannel(key);

        enabled = true;
        plugin.getServer().getMessenger().registerOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, this);

        long period = Math.max(10L, plugin.getConfig().getLong("settings.integration.proxy.sync-interval-seconds", 60L)) * 20L;
        plugin.getSchedulerManager().runTaskTimer(this::periodicSync, 100L, period);
        plugin.infoMessage("Proxy bridge enabled (channel " + CHANNEL + ", network key fingerprint " + key.fingerprint() + ").");

        // Scheduled tasks first run once the server has finished starting (graves are loaded by then).
        plugin.getSchedulerManager().runTask(this::onStartupComplete);
    }

    /**
     * Queues a full sync of every grave on this server. It is sent as soon as a GravesX proxy is reachable:
     * proxy messages travel over a player's connection, so on a fresh start that is when the first player joins.
     */
    private void onStartupComplete() {
        if (!enabled)
            return;

        startupComplete = true;
        Map<UUID, List<Grave>> snapshot = snapshotGraves();
        int graves = snapshot.values().stream().mapToInt(List::size).sum();
        plugin.infoMessage("Proxy sync: " + graves + " grave(s) of " + snapshot.size()
                + " player(s) will be sent to the GravesX proxy once it is reachable.");

        // After /graves reload players are already online: ask the proxy to introduce itself (it answers with QUERY).
        Player carrier = anyPlayer();
        if (carrier != null) {
            send(carrier, build(PING, out -> { }));
        }
    }

    /**
     * Sends every grave on this server to the proxy: SYNC_BEGIN, one GRAVES_UPDATE per owner (spread over ticks),
     * SYNC_END. The proxy confirms with SYNC_COMPLETE; until then the sync is retried.
     *
     * @param carrier the online player whose connection carries the sync
     */
    private void startFullSync(Player carrier) {
        if (!enabled || !startupComplete || syncInProgress)
            return;

        syncInProgress = true;
        long id = SYNC_IDS.nextLong() | 1L; // never 0
        pendingSyncId = id;

        Map<UUID, List<Grave>> snapshot = snapshotGraves();
        List<UUID> owners = new ArrayList<>(snapshot.keySet());
        int graveCount = snapshot.values().stream().mapToInt(List::size).sum();

        send(carrier, build(SYNC_BEGIN, out -> out.writeLong(id)));
        sendSyncBatch(carrier, id, snapshot, owners, 0, graveCount);
    }

    /**
     * Sends the next batch of owners in a full sync, then SYNC_END once every owner is sent.
     * If the carrier leaves, the sync restarts with another player.
     *
     * @param carrier the online player whose connection carries the sync
     * @param id the sync id sent in SYNC_BEGIN
     * @param snapshot every owner's graves, taken when the sync started
     * @param owners the owners to send, in order
     * @param from index in {@code owners} to start this batch at
     * @param graveCount total graves in the sync, for the log
     */
    private void sendSyncBatch(Player carrier, long id, Map<UUID, List<Grave>> snapshot, List<UUID> owners, int from, int graveCount) {
        if (!enabled || pendingSyncId != id)
            return;

        if (!carrier.isOnline()) {
            // The proxy will not confirm an incomplete sync; try again with someone else.
            syncInProgress = false;
            Player next = anyPlayer();
            if (next != null) startFullSync(next);
            return;
        }

        int to = Math.min(owners.size(), from + SYNC_OWNERS_PER_TICK);
        for (int i = from; i < to; i++) {
            UUID owner = owners.get(i);
            sendGraves(owner, snapshot.get(owner), carrier, true);
        }

        if (to < owners.size()) {
            plugin.getSchedulerManager().runTaskLater(carrier, () -> sendSyncBatch(carrier, id, snapshot, owners, to, graveCount), 1L);
            return;
        }

        send(carrier, build(SYNC_END, out -> {
            out.writeLong(id);
            out.writeInt(owners.size());
        }));
        plugin.debugMessage("ProxyBridge: full sync sent (" + graveCount + " graves, " + owners.size() + " players), waiting for proxy", 1);

        // No confirmation in time: allow a retry from the periodic sync or the next QUERY.
        plugin.getSchedulerManager().runTaskLater(() -> {
            if (pendingSyncId == id) syncInProgress = false;
        }, SYNC_CONFIRM_TIMEOUT_TICKS);
    }

    /**
     * Every non-abandoned grave on this server, grouped by owner.
     *
     * @return owner UUID to that owner's graves
     */
    private Map<UUID, List<Grave>> snapshotGraves() {
        Map<UUID, List<Grave>> byOwner = new java.util.HashMap<>();
        for (Grave grave : plugin.getCacheManager().getGraveMap().values()) {
            if (grave != null && !grave.isAbandoned() && grave.getOwnerUUID() != null) {
                byOwner.computeIfAbsent(grave.getOwnerUUID(), k -> new ArrayList<>()).add(grave);
            }
        }
        return byOwner;
    }

    /**
     * Stops the bridge: unregisters the channel, cancels countdowns and clears all state.
     */
    public void disable() {
        if (!enabled)
            return;
        enabled = false;
        plugin.getServer().getMessenger().unregisterOutgoingPluginChannel(plugin, CHANNEL);
        plugin.getServer().getMessenger().unregisterIncomingPluginChannel(plugin, CHANNEL, this);
        lastFingerprint.clear();
        dirty.clear();
        pending.clear();
        awaiting.clear();
        listRequests.clear();
        for (UUID id : new ArrayList<>(warmups.keySet())) {
            cancelWarmup(id);
        }
        proxyDetected = false;
        serverName = null;
        channel = null;
    }

    /**
     * Gets this server's name on the proxy network.
     *
     * @return The server name, or null if no GravesX proxy has told us yet.
     */
    public String getServerName() {
        return serverName;
    }

    /**
     * Checks whether the bridge is running.
     *
     * @return true if proxy support is on and the network key is valid
     */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Whether network graves should be shown to this player: proxy support is on, a GravesX proxy has
     * answered, the player may use network features and the list GUI has network graves enabled.
     *
     * @param player the player opening their grave list
     * @return true if network graves should be requested
     */
    public boolean isNetworkListAvailable(Player player) {
        return enabled && proxyDetected
                && plugin.getConfig().getBoolean("gui.menu.list.network.enabled", true)
                && plugin.getPermissionManager().hasGrantedPermission("graves.network", player);
    }

    /**
     * Asks the proxy for the player's graves on other servers. The callback runs on the player's thread with the
     * graves, or with an empty list if the proxy does not answer in time.
     *
     * @param player the player whose graves to list; also carries the request
     * @param callback receives the graves on other servers, on the player's thread
     */
    public void requestNetworkList(Player player, Consumer<List<NetworkGrave>> callback) {
        ListRequest request = new ListRequest(tokens.incrementAndGet(), callback);
        listRequests.put(player.getUniqueId(), request);
        send(player, build(NETWORK_LIST_REQUEST, out -> { }));

        plugin.getSchedulerManager().runTaskLater(player, () -> {
            if (listRequests.remove(player.getUniqueId(), request) && player.isOnline()) {
                plugin.debugMessage("ProxyBridge: no network list from proxy, showing local graves only", 2);
                callback.accept(List.of());
            }
        }, LIST_TIMEOUT_TICKS);
    }

    /**
     * Sends the player to a grave on another server (clicked in the grave list GUI).
     *
     * @param player the player who clicked the grave
     * @param grave the grave on another server
     */
    public void teleportToGrave(Player player, NetworkGrave grave) {
        startNetworkTeleport(player, grave.server(), grave.id(), grave);
    }

    /**
     * Source-server half of a network teleport: permission check, {@link GraveNetworkPreTeleportEvent},
     * the optional countdown, then the request to the proxy.
     *
     * @param player the player teleporting
     * @param server the server the grave is on
     * @param graveId the grave's UUID
     * @param grave the grave's details when picked in the GUI, or null when picked by command
     */
    private void startNetworkTeleport(Player player, String server, UUID graveId, NetworkGrave grave) {
        if (!enabled)
            return;

        if (!plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport", player)) {
            plugin.getEntityManager().sendMessage("message.permission-denied", player);
            return;
        }

        GraveNetworkPreTeleportEvent pre = new GraveNetworkPreTeleportEvent(player, serverName, server, graveId, grave);
        plugin.getServer().getPluginManager().callEvent(pre);
        if (pre.isCancelled())
            return;

        Runnable send = () -> request(player, build(TELEPORT_GRAVE_REQUEST, out -> {
            out.writeUTF(server);
            writeUuid(out, graveId);
        }));

        long delay = Math.max(0L, plugin.getConfig().getLong("settings.integration.proxy.teleport.delay", 0L));
        if (delay == 0L || plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport.delay-bypass", player)) {
            send.run();
            return;
        }

        startWarmup(player, server, delay, send);
    }

    /**
     * Counts down on the source server before the player is handed to the proxy, like the local teleport delay.
     *
     * @param player the player teleporting
     * @param server the server the grave is on, shown in the boss bar
     * @param delaySeconds how long to count down, in seconds
     * @param send sends the teleport request when the countdown ends
     */
    private void startWarmup(Player player, String server, long delaySeconds, Runnable send) {
        UUID id = player.getUniqueId();
        cancelWarmup(id);

        String path = "settings.integration.proxy.teleport.";
        boolean cancelOnMove = plugin.getConfig().getBoolean(path + "cancel-on-move", true);
        boolean strict = plugin.getConfig().getBoolean(path + "strict", false);
        // Translated per player (client locale, with the usual language fallbacks).
        String waiting = plugin.getLanguageManager().get(player, "message.network.teleport-waiting");

        BossBar bossBar = plugin.getServer().createBossBar(
                formatWarmup(waiting, player, server, delaySeconds), BarColor.RED, BarStyle.SOLID);
        bossBar.addPlayer(player);

        Location start = player.getLocation().clone();
        long[] secondsLeft = {delaySeconds};
        SchedulerManager.Task[] taskRef = new SchedulerManager.Task[1];

        Runnable stop = () -> {
            bossBar.removeAll();
            if (taskRef[0] != null) taskRef[0].cancel();
        };
        warmups.put(id, stop);

        taskRef[0] = plugin.getSchedulerManager().returnable().runTaskTimer(player, () -> {
            if (!warmups.containsKey(id)) {
                stop.run();
                return;
            }

            if (!player.isOnline()) {
                cancelWarmup(id);
                return;
            }

            if (cancelOnMove) {
                Location now = player.getLocation();
                boolean moved = strict ? !now.equals(start) : !now.getBlock().equals(start.getBlock());
                if (moved) {
                    cancelWarmup(id);
                    plugin.getEntityManager().sendMessage("message.teleport-cancelled", player);
                    return;
                }
            }

            if (secondsLeft[0] > 0) {
                bossBar.setTitle(formatWarmup(waiting, player, server, secondsLeft[0]));
                bossBar.setProgress(Math.max(0.0, Math.min(1.0, (double) secondsLeft[0] / delaySeconds)));
                secondsLeft[0]--;
                return;
            }

            cancelWarmup(id);
            send.run();
        }, 0L, 20L);
    }

    /**
     * Stops a player's countdown and removes its boss bar, if one is running.
     *
     * @param id UUID of the player
     */
    private void cancelWarmup(UUID id) {
        Runnable stop = warmups.remove(id);
        if (stop != null)
            stop.run();
    }

    /**
     * Fills in the countdown boss bar text.
     *
     * @param text message.network.teleport-waiting from the player's language
     * @param player the player, for PlaceholderAPI
     * @param server replaces %server%
     * @param seconds replaces %seconds%
     * @return the formatted title
     */
    private String formatWarmup(String text, Player player, String server, long seconds) {
        String parsed = StringUtil.parseString(text
                .replace("%server%", server)
                .replace("%seconds%", String.valueOf(seconds)), player, plugin);
        return plugin.getIntegrationManager().hasMiniMessage() ? MiniMessage.parseString(parsed) : parsed;
    }

    /**
     * A player joined this server: introduce ourselves and push their graves.
     *
     * @param player the player who joined
     */
    public void onPlayerJoin(Player player) {
        if (!enabled) return;
        cancelWarmup(player.getUniqueId()); // left over from a previous session on this server
        plugin.getSchedulerManager().runTaskLater(player, () -> {
            if (!player.isOnline()) return;
            sendHello(player);
            lastFingerprint.remove(player.getUniqueId());
            sendGraves(player.getUniqueId(), player);
            flushDirty(player);
        }, 20L);
    }

    /**
     * A grave owned by this player was created or removed (called by DataManager for every add/remove).
     * Bursts, for example a purge of many graves, are coalesced into one update per owner.
     *
     * @param owner UUID of the grave owner; null is ignored
     */
    public void onGraveChanged(UUID owner) {
        if (!enabled || owner == null)
            return;

        if (!pending.add(owner))
            return;

        plugin.getSchedulerManager().runTaskLater(() -> {
            pending.remove(owner);
            if (!sync(owner)) {
                dirty.add(owner);
            }
        }, 20L);
    }

    /**
     * Runs every sync-interval-seconds: retries an unconfirmed full sync, otherwise resends the graves of
     * online players that changed and of owners whose update could not be sent earlier.
     */
    private void periodicSync() {
        if (!enabled)
            return;

        Player carrier = anyPlayer();

        // Retry a full sync the proxy has not confirmed yet.
        if (carrier != null && proxyDetected && fullSyncNeeded && !syncInProgress) {
            startFullSync(carrier);
            return;
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            sendGraves(player.getUniqueId(), player);
        }

        if (carrier != null)
            flushDirty(carrier);
    }

    /**
     * Sends the graves of owners whose update could not be sent earlier because nobody was online.
     *
     * @param carrier the online player whose connection carries the updates
     */
    private void flushDirty(Player carrier) {
        for (UUID owner : new ArrayList<>(dirty)) {
            if (dirty.remove(owner)) {
                sendGraves(owner, carrier);
            }
        }
    }

    /**
     * Finds a player to carry messages to the proxy.
     *
     * @return any online player, or null if nobody is online
     */
    private Player anyPlayer() {
        for (Player p : Bukkit.getOnlinePlayers()) return p;
        return null;
    }

    /**
     * Sends an owner's graves now, using the owner or any other online player as carrier.
     *
     * @param owner UUID of the grave owner
     * @return true if sent, false if nobody is online to carry the message
     */
    private boolean sync(UUID owner) {
        Player carrier = Bukkit.getPlayer(owner);

        if (carrier == null)
            carrier = anyPlayer();

        if (carrier == null)
            return false;

        lastFingerprint.remove(owner);
        sendGraves(owner, carrier);
        return true;
    }

    /**
     * Tells the proxy this server runs GravesX, with its protocol version and plugin version.
     *
     * @param carrier the online player whose connection carries the message
     */
    private void sendHello(Player carrier) {
        send(carrier, build(HELLO, out -> {
            out.writeInt(PROTOCOL_VERSION);
            out.writeUTF(plugin.getDescription().getVersion());
        }));
    }

    /**
     * Sends an owner's graves if they changed since they were last sent.
     *
     * @param owner UUID of the grave owner
     * @param carrier the online player whose connection carries the message
     */
    private void sendGraves(UUID owner, Player carrier) {
        sendGraves(owner, plugin.getGraveManager().getGraveList(owner), carrier, false);
    }

    /**
     * Sends one owner's graves to the proxy.
     *
     * @param owner UUID of the grave owner
     * @param ownerGraves the owner's graves on this server
     * @param carrier the online player whose connection carries the message
     * @param force send even if nothing changed since the last send (full sync)
     */
    private void sendGraves(UUID owner, List<Grave> ownerGraves, Player carrier, boolean force) {
        boolean onlyLoaded = plugin.getConfig().getBoolean("settings.integration.proxy.only-loaded-worlds", false);
        int max = Math.max(1, plugin.getConfig().getInt("settings.integration.proxy.max-synced-graves", 200));

        List<Grave> graves = new ArrayList<>();
        for (Grave grave : ownerGraves) {
            LocationData ld = grave.getLocationDeathData();
            if (ld == null || ld.getWorldName() == null)
                continue;

            if (onlyLoaded && Bukkit.getWorld(ld.getWorldName()) == null)
                continue;

            graves.add(grave);
        }

        graves.sort(Comparator.comparingLong(Grave::getTimeCreation).reversed());

        int fingerprint = graves.size();
        for (Grave g : graves)  {
            fingerprint = 31 * fingerprint + g.getUUID().hashCode();
        }

        Integer previous = lastFingerprint.put(owner, fingerprint);
        if (!force && previous != null && previous == fingerprint) return;

        List<Grave> shown = graves.size() > max ? graves.subList(0, max) : graves;
        send(carrier, build(GRAVES_UPDATE, out -> {
            writeUuid(out, owner);
            out.writeInt(graves.size());
            out.writeInt(shown.size());

            for (Grave g : shown) {
                LocationData ld = g.getLocationDeathData();
                writeUuid(out, g.getUUID());
                out.writeUTF(ld.getWorldName());
                out.writeDouble(ld.getX());
                out.writeDouble(ld.getY());
                out.writeDouble(ld.getZ());
                out.writeLong(g.getTimeCreation());
            }
        }));
    }

    /**
     * Signs a message and sends it to the proxy over a player's connection, on that player's thread.
     *
     * @param carrier the online player whose connection carries the message
     * @param data the unsigned message (opcode and payload)
     */
    private void send(Player carrier, byte[] data) {
        if (carrier == null || !enabled)
            return;

        SecureChannel ch = channel;
        if (ch == null)
            return;

        byte[] sealed = ch.seal(SecureChannel.Direction.TO_PROXY, carrier.getUniqueId(), data);
        plugin.getSchedulerManager().execute(carrier, () -> {
            if (carrier.isOnline()) {
                carrier.sendPluginMessage(plugin, CHANNEL, sealed);
            }
        });
    }

    /**
     * Handles a message from the proxy. Messages that are not signed with the network key are dropped.
     *
     * @param channel the plugin message channel; only {@value #CHANNEL} is handled
     * @param player the player whose connection carried the message
     * @param message the signed message
     */
    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!enabled || !CHANNEL.equals(channel)) return;

        // Anything not signed with our network key is dropped: it may come from a client connected directly
        // to this server, or from a proxy that has a different key.
        byte[] body;
        try {
            body = this.channel.open(SecureChannel.Direction.TO_SERVER, player.getUniqueId(), message);
        } catch (SecurityException e) {
            long now = System.currentTimeMillis();
            if (now - lastRejectWarning > 60_000L) {
                lastRejectWarning = now;
                plugin.getLogger().warning("Rejected a GravesX network message carried by " + player.getName() + ": "
                        + e.getMessage() + ". If your proxy sent it, check that settings.integration.proxy.key matches"
                        + " the proxy's proxy-key.txt.");
            }
            return;
        }

        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(body))) {
            byte op = in.readByte();
            proxyDetected = true;
            switch (op) {
                case QUERY -> {
                    in.readInt(); // proxy protocol version; HELLO reports ours and the proxy warns on mismatch
                    if (in.available() > 0) {
                        serverName = in.readUTF();
                    }
                    if (in.available() >= Long.BYTES) {
                        long session = in.readLong();
                        if (!hasProxySession || session != proxySession) {
                            // First contact since this server started, or the proxy restarted: send everything.
                            proxySession = session;
                            hasProxySession = true;
                            fullSyncNeeded = true;
                        }
                    }
                    sendHello(player);

                    if (fullSyncNeeded && startupComplete) {
                        startFullSync(player);
                    } else {
                        lastFingerprint.remove(player.getUniqueId());
                        sendGraves(player.getUniqueId(), player);
                    }
                }

                case SYNC_COMPLETE -> {
                    long id = in.readLong();
                    if (id == pendingSyncId) {
                        pendingSyncId = 0L;
                        syncInProgress = false;
                        fullSyncNeeded = false;
                        plugin.infoMessage("Proxy sync: the GravesX proxy confirmed it has every grave on this server.");
                    }
                }

                case ACK -> awaiting.remove(player.getUniqueId());

                case TELEPORT_EXECUTE -> {
                    UUID target = readUuid(in);
                    UUID grave = readUuid(in);
                    String origin = in.available() > 0 ? in.readUTF() : "";
                    if (target.equals(player.getUniqueId())) {
                        executeTeleport(player, grave, origin.isEmpty() ? null : origin);
                    }
                }

                case NETWORK_RESPONSE -> {
                    awaiting.remove(player.getUniqueId());
                    showNetwork(player, in);
                }

                case NETWORK_LIST_RESPONSE -> {
                    List<NetworkGrave> graves = readNetworkList(in);
                    ListRequest request = listRequests.remove(player.getUniqueId());
                    if (request != null) {
                        plugin.getSchedulerManager().execute(player, () -> {
                            if (player.isOnline()) request.callback().accept(graves);
                        });
                    }
                }

                default -> plugin.debugMessage("ProxyBridge: unknown opcode " + op, 2);
            }
        } catch (IOException | RuntimeException e) {
            plugin.debugMessage("ProxyBridge: malformed message from proxy: " + e, 2);
        }
    }

    /**
     * Target-server half of a network teleport: find the grave, fire {@link GraveNetworkTeleportEvent},
     * teleport, then fire {@link GraveNetworkPostTeleportEvent}. A cancel sends the player back.
     *
     * @param player the player who arrived
     * @param graveId UUID of the grave to teleport to
     * @param origin the server the teleport started on, or null if the proxy did not say
     */
    private void executeTeleport(Player player, UUID graveId, String origin) {
        plugin.getSchedulerManager().runTaskLater(player, () -> {
            if (!player.isOnline()) return;

            if (!plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport", player)) {
                plugin.getEntityManager().sendMessage("message.permission-denied", player);
                return;
            }

            Grave grave = null;
            for (Grave g : plugin.getGraveManager().getGraveList(player)) {
                if (g.getUUID().equals(graveId)) {
                    grave = g;
                    break;
                }
            }

            if (grave == null) {
                message(player, "grave-gone");
                return;
            }

            Location deathLoc = grave.getLocationDeath();
            if (deathLoc == null || deathLoc.getWorld() == null) {
                message(player, "location-unavailable");
                return;
            }

            Location base = deathLoc;
            if (!plugin.getPermissionManager().hasGrantedPermission("graves.teleport.command.free", player)) {
                List<Location> options = plugin.getGraveManager().getGraveLocationList(player.getLocation(), grave);
                if (options.isEmpty()) {
                    message(player, "teleport-failed");
                    return;
                }
                base = options.get(0);
            }

            Grave finalGrave = grave;
            Location finalBase = base;
            // The countdown already ran on the source server, so no local delay here.
            plugin.getEntityManager().resolveGraveTeleportLocation(player, base, grave, target -> {
                if (target == null) {
                    plugin.getEntityManager().sendMessage("message.teleport-failure", player, finalBase, finalGrave);
                    return;
                }
                teleportArrived(player, finalGrave, target, origin);
            });
        }, 20L);
    }

    /**
     * Fires GraveNetworkTeleportEvent, teleports the player, then fires GraveNetworkPostTeleportEvent.
     * A cancelled event sends the player back, or undoes the teleport on the same server.
     *
     * @param player the player teleporting
     * @param grave the grave
     * @param target the safe spot next to the grave
     * @param origin the server the teleport started on, or null if unknown
     */
    private void teleportArrived(Player player, Grave grave, Location target, String origin) {
        String here = serverName != null ? serverName : "";

        GraveNetworkTeleportEvent event = new GraveNetworkTeleportEvent(player, origin, here, grave, target);
        plugin.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            plugin.debugMessage("ProxyBridge: GraveNetworkTeleportEvent cancelled for " + player.getName(), 2);
            if (event.isCrossServer()) {
                returnToOrigin(player, origin);
            }
            return;
        }

        Location from = player.getLocation().clone();
        CompatibilityTeleport.teleportSafely(player, event.getLocation(), plugin).whenComplete((ok, exception) ->
                plugin.getSchedulerManager().execute(player, () -> {
                    if (!player.isOnline())
                        return;

                    if (exception != null || !Boolean.TRUE.equals(ok)) {
                        message(player, "teleport-failed");
                        return;
                    }

                    Location to = player.getLocation().clone();
                    GraveNetworkPostTeleportEvent post = new GraveNetworkPostTeleportEvent(player, origin, here, grave, from, to);
                    plugin.getServer().getPluginManager().callEvent(post);

                    if (post.isCancelled()) {
                        plugin.debugMessage("ProxyBridge: GraveNetworkPostTeleportEvent cancelled for " + player.getName(), 2);
                        if (post.isCrossServer()) {
                            returnToOrigin(player, origin);
                        } else {
                            CompatibilityTeleport.teleportSafely(player, from, plugin);
                        }
                        return;
                    }

                    plugin.getEntityManager().sendMessage("message.teleport", player, to, grave);
                    plugin.getEntityManager().playPlayerSound("sound.teleport", player, to, grave);
                }));
    }

    /**
     * Asks the proxy to send the player back to the server the network teleport started on.
     *
     * @param player the player to send back
     * @param origin the server the teleport started on; nothing happens if it is null, empty or this server
     */
    private void returnToOrigin(Player player, String origin) {
        if (origin == null || origin.isEmpty() || origin.equalsIgnoreCase(serverName))
            return;

        send(player, build(RETURN_REQUEST, out -> out.writeUTF(origin)));
    }

    /**
     * Handles {@code /graves network}: grave counts per server, {@code list {server}} to list one server's
     * graves, and {@code tp {server} {grave-uuid}} to teleport.
     *
     * @param sender who ran the command; must be a player
     * @param args the arguments, with {@code network} as the first one
     */
    public void handleCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            String text = format(null, "players-only", false);
            if (!text.isEmpty()) sender.sendMessage(text);
            return;
        }

        if (!plugin.getPermissionManager().hasGrantedPermission("graves.network", player)) {
            plugin.getEntityManager().sendMessage("message.permission-denied", player);
            return;
        }

        if (!enabled) {
            message(player, "disabled");
            return;
        }

        String sub = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            // The proxy identifies the player from the connection that carried the message.
            case "" -> request(player, build(NETWORK_REQUEST, out -> out.writeUTF("")));

            case "list" -> {
                if (args.length < 3) {
                    message(player, "usage-list");
                    return;
                }
                request(player, build(NETWORK_REQUEST, out -> out.writeUTF(args[2])));
            }

            case "tp", "teleport" -> {
                if (!plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport", player)) {
                    plugin.getEntityManager().sendMessage("message.permission-denied", player);
                    return;
                }
                if (args.length < 4) {
                    message(player, "usage-teleport");
                    return;
                }
                UUID graveId;
                try {
                    graveId = UUID.fromString(args[3]);
                } catch (IllegalArgumentException e) {
                    message(player, "invalid-uuid");
                    return;
                }
                startNetworkTeleport(player, args[2], graveId, null);
            }

            default -> {
                message(player, "help-overview");
                message(player, "help-list");
                message(player, "help-teleport");
            }
        }
    }

    /**
     * Suggests subcommands for {@code /graves network}.
     *
     * @param sender who is typing
     * @param args the arguments typed so far, with {@code network} first
     * @return the suggestions
     */
    public List<String> tabComplete(CommandSender sender, String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 2) {
            result.add("list");
            result.add("tp");
        }

        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        result.removeIf(s -> !s.startsWith(prefix));

        return result;
    }

    /**
     * Sends a request to the proxy and tells the player if no answer arrives within 3 seconds.
     *
     * @param player the player making the request; also carries it
     * @param data the unsigned request
     */
    private void request(Player player, byte[] data) {
        long token = tokens.incrementAndGet();
        awaiting.put(player.getUniqueId(), token);
        send(player, data);

        plugin.getSchedulerManager().runTaskLater(player, () -> {
            if (awaiting.remove(player.getUniqueId(), token)) {
                message(player, "no-response");
            }
        }, 60L);
    }

    /**
     * Shows the answer to {@code /graves network}: counts per server and, if asked, one server's graves
     * with [Teleport] buttons.
     *
     * @param player the player who ran the command
     * @param in the rest of the NETWORK_RESPONSE message
     * @throws IOException if reading or writing fails
     */
    private void showNetwork(Player player, DataInputStream in) throws IOException {
        readUuid(in); // player id, already known
        String detail = in.readUTF();
        int servers = in.readInt();

        boolean canTeleport = plugin.getPermissionManager().hasGrantedPermission("graves.network.teleport", player);

        message(player, "header");

        if (servers == 0) {
            line(player, "no-servers");
        }

        for (int i = 0; i < servers; i++) {
            String name = in.readUTF();
            boolean here = in.readBoolean();
            boolean installed = in.readBoolean();
            int count = in.readInt();

            TextComponent line = component(format(player, "server", false, "server", name));
            if (!installed) {
                line.addExtra(component(format(player, "not-detected", false, "server", name)));
            } else {
                String countKey = count == 0 ? "count-none" : count == 1 ? "count-one" : "count-many";
                line.addExtra(component(format(player, countKey, false, "server", name, "count", String.valueOf(count))));
                if (here) {
                    line.addExtra(component(format(player, "you-are-here", false, "server", name)));
                }
                if (count > 0) {
                    line.addExtra(button(format(player, "button-list", false, "server", name), "/graves network list " + name));
                }
            }
            send(player, line);
        }

        int graves = in.readInt();

        if (!detail.isEmpty()) {
            line(player, "detail-header", "server", detail);
            if (graves == 0) {
                line(player, "detail-none", "server", detail);
            }
        }
        long now = System.currentTimeMillis();

        for (int i = 0; i < graves; i++) {
            UUID graveId = readUuid(in);
            String world = in.readUTF();
            double x = in.readDouble();
            double y = in.readDouble();
            double z = in.readDouble();
            long created = in.readLong();

            TextComponent line = component(format(player, "grave", false,
                    "server", detail,
                    "world", world,
                    "x", String.valueOf(Math.round(x)),
                    "y", String.valueOf(Math.round(y)),
                    "z", String.valueOf(Math.round(z)),
                    "age", age(plugin, player, now - created)));
            if (canTeleport && !detail.isEmpty()) {
                line.addExtra(button(format(player, "button-teleport", false, "server", detail), "/graves network tp " + detail + " " + graveId));
            }

            send(player, line);
        }
    }

    /**
     * Formats {@code message.network.<key>} from the player's language: replaces %name% placeholders
     * (given as name, value pairs), PlaceholderAPI/colour codes and MiniMessage.
     *
     * @param player the viewer, or null for the server's default language
     * @param key the key under {@code message.network}
     * @param withPrefix whether to put {@code message.prefix} in front
     * @param replacements placeholder names and values in pairs, e.g. {@code "server", "lobby"}
     * @return the formatted text, or "" when the message is empty (disabled)
     */
    private String format(Player player, String key, boolean withPrefix, String... replacements) {
        String text = plugin.getLanguageManager().get(player, "message.network." + key);
        if (text == null || text.isEmpty())
            return "";

        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace("%" + replacements[i] + "%", replacements[i + 1]);
        }

        if (withPrefix) {
            String prefix = plugin.getLanguageManager().get(player, "message.prefix");
            if (prefix != null && !prefix.isEmpty()) text = prefix + text;
        }

        String parsed = player != null ? StringUtil.parseString(text, player, plugin) : StringUtil.parseString(text, plugin);
        return plugin.getIntegrationManager().hasMiniMessage() ? MiniMessage.parseString(parsed) : parsed;
    }

    /**
     * Sends {@code message.network.<key>} with the language prefix, unless the message is empty.
     *
     * @param player the player to send it to
     * @param key the key under {@code message.network}
     * @param replacements placeholder names and values in pairs
     */
    private void message(Player player, String key, String... replacements) {
        String text = format(player, key, true, replacements);
        if (!text.isEmpty()) player.sendMessage(text);
    }

    /**
     * Sends {@code message.network.<key>} without the prefix (list lines), unless the message is empty.
     *
     * @param player the player to send it to
     * @param key the key under {@code message.network}
     * @param replacements placeholder names and values in pairs
     */
    private void line(Player player, String key, String... replacements) {
        String text = format(player, key, false, replacements);
        if (!text.isEmpty()) player.sendMessage(text);
    }

    /**
     * Builds a chat component from legacy-coloured text.
     *
     * @param legacyText text with section-sign colour codes
     * @return the chat component
     */
    private static TextComponent component(String legacyText) {
        return new TextComponent(TextComponent.fromLegacyText(legacyText));
    }

    /**
     * Sends a chat line unless it is empty.
     *
     * @param player the player to send it to
     * @param line the chat line
     */
    private static void send(Player player, TextComponent line) {
        if (!line.toPlainText().isEmpty()) player.spigot().sendMessage(line);
    }

    /**
     * Reads the graves in a NETWORK_LIST_RESPONSE.
     *
     * @param in the rest of the message
     * @return the graves, grouped by server
     * @throws IOException if reading or writing fails
     */
    private static List<NetworkGrave> readNetworkList(DataInputStream in) throws IOException {
        List<NetworkGrave> graves = new ArrayList<>();
        int servers = in.readInt();
        for (int s = 0; s < servers; s++) {
            String server = in.readUTF();
            in.readInt(); // total on that server; we list what was sent
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                graves.add(new NetworkGrave(server, readUuid(in), in.readUTF(),
                        in.readDouble(), in.readDouble(), in.readDouble(), in.readLong()));
            }
        }
        return graves;
    }

    /**
     * Builds clickable chat text that runs a command.
     *
     * @param legacyText the button text, with section-sign colour codes
     * @param command the command to run when clicked
     * @return the button
     */
    private static TextComponent button(String legacyText, String command) {
        TextComponent component = component(legacyText);
        component.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
        return component;
    }

    /**
     * How old something is, in the viewer's language (message.network.age-minutes / -hours / -days).
     * Returns the raw language text (colour codes not yet parsed), to be placed into another message.
     *
     * @param plugin the GravesX plugin, for the language files
     * @param viewer the player reading it, or null for the server's default language
     * @param millis the age in milliseconds
     * @return e.g. {@code 5m ago}, {@code 3h ago} or {@code 2d ago}
     */
    public static String age(Graves plugin, Player viewer, long millis) {
        long minutes = Math.max(0L, millis) / 60_000L;
        long hours = minutes / 60;

        String key;
        long amount;
        if (minutes < 60) {
            key = "age-minutes";
            amount = minutes;
        } else if (hours < 48) {
            key = "age-hours";
            amount = hours;
        } else {
            key = "age-days";
            amount = hours / 24;
        }

        String text = plugin.getLanguageManager().get(viewer, "message.network." + key);
        return (text == null ? "" : text).replace("%amount%", String.valueOf(amount));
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
     * Builds an unsigned message: the opcode, then the payload. {@link #send(Player, byte[])} signs it.
     *
     * @param op the opcode
     * @param writer writes the payload
     * @return the message bytes
     */
    private static byte[] build(byte op, Writer writer) {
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
     * Writes a UUID as two longs.
     *
     * @param out the message being built
     * @param uuid the UUID to write
     * @throws IOException if reading or writing fails
     */
    private static void writeUuid(DataOutputStream out, UUID uuid) throws IOException {
        out.writeLong(uuid.getMostSignificantBits());
        out.writeLong(uuid.getLeastSignificantBits());
    }

    /**
     * Reads a UUID written as two longs.
     *
     * @param in the message being read
     * @return the UUID
     * @throws IOException if reading or writing fails
     */
    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}
