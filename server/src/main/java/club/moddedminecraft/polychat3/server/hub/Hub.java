package club.moddedminecraft.polychat3.server.hub;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.Protocol;
import club.moddedminecraft.polychat3.core.payloads.Payload;
import club.moddedminecraft.polychat3.core.payloads.PayloadCodec;
import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ProtocolError;
import club.moddedminecraft.polychat3.core.payloads.ProtocolException;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SBan;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SChatMessage;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SEvent;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SHandshake;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SMute;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerJoin;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerList;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SServerInfo;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SServerStatus;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SWarn;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CAcknowledgement;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CHandshakeAccepted;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CMute;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CMuteList;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CSystemMessage;
import club.moddedminecraft.polychat3.server.net.Connection;

/**
 * The core of the polychat server. Every event from the endpoint runs on one thread here, so the hub's
 * state needs no locks. Accepts or refuses each connection's handshake, then acknowledges its events and relays
 * them to the other game servers, and keeps the network's mute list and ban list, as described in PROTOCOL.md.
 */
public final class Hub {
    private static final Logger LOG = LoggerFactory.getLogger(Hub.class);
    private static final long HANDSHAKE_TIMEOUT_SECONDS = 5;
    private static final int MAX_INVALID_FRAMES = 3;
    /** How often the hub looks for servers that went quiet. */
    private static final long QUIET_CHECK_SECONDS = 5;
    /** How often the hub fails commands that got no answer in time. */
    private static final long EXPIRE_CHECK_SECONDS = 1;
    /** How often the hub lifts the bans and mutes that have run out. */
    private static final long END_CHECK_SECONDS = 30;
    /** The date and time a ban ends, as the banned player reads it. */
    private static final DateTimeFormatter BAN_END = DateTimeFormatter
            .ofPattern("d MMM yyyy HH:mm 'UTC'", Locale.ENGLISH)
            .withZone(ZoneOffset.UTC);

    private final byte[] token;
    /** Sent in {@code handshakeAccepted}, so clients know a restarted hub has nothing to replay. */
    private final long session = System.currentTimeMillis();
    /** Accepted connections, by server id. */
    private final Map<String, Connection> servers = new HashMap<>();
    /** The last accepted {@code seq} for each game server, kept across its connections. */
    private final SequenceTracker sequences = new SequenceTracker();
    /** Builds the frames to relay to other game servers, numbered with the hub's relay {@code seq}. */
    private final Relay relay = new Relay();
    /** Each game server's details, state and players, as of its latest handshake and events. */
    private final Roster roster = new Roster();
    /** Who is muted across the network, saved to a file on every change. */
    private final Mutes mutes;
    /** Who is banned across the network, saved to a file on every change. */
    private final Bans bans;
    /** Who is on the network's whitelist, saved to a file on every change. */
    private final Whitelist whitelist;
    /** The commands that enforce the hub's lists, waiting for each game server, which gets them one at a time. */
    private final CommandQueue queue = new CommandQueue();
    /** Every warn given across the network, saved to a file on every change. */
    private final Warns warns;
    /** The commands sent to game servers with {@code runCommand} that have no answer yet. */
    private final CommandBroker commands;
    /** The modules' handlers, which get every relayed frame. */
    private final Dispatcher dispatcher = new Dispatcher();
    /** The server ids modules have claimed, each with the name its frames carry, such as discord and Discord. */
    private final Map<String, String> claimed = new HashMap<>();
    /** The hub thread. Everything the hub does runs on it. */
    private final ScheduledExecutorService thread = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread hubThread = new Thread(runnable, "polychat-hub");
        // The endpoint's threads keep the process alive; this one shouldn't block exit
        hubThread.setDaemon(true);
        return hubThread;
    });

    /**
     * @param token the shared {@code server_token} every client must send in its handshake.
     * @param mutesFile where the mute list is kept; a missing file means nobody is muted.
     * @param bansFile where the ban list is kept; a missing file means nobody was ever banned.
     * @param warnsFile where the warns are kept; a missing file means nobody was ever warned.
     * @param whitelistFile where the whitelist is kept; a missing file means nobody was ever added.
     * @param commandTimeoutSeconds how long a game server has to answer a {@code runCommand}.
     * @throws IOException if the mute list, the ban list, the warns or the whitelist can't be read.
     */
    public Hub(String token, Path mutesFile, Path bansFile, Path warnsFile, Path whitelistFile,
            int commandTimeoutSeconds) throws IOException {
        this.token = token.getBytes(StandardCharsets.UTF_8);
        this.mutes = new Mutes(mutesFile);
        mutes.load();
        this.bans = new Bans(bansFile);
        bans.load();
        this.warns = new Warns(warnsFile);
        warns.load();
        this.whitelist = new Whitelist(whitelistFile);
        whitelist.load();
        commands = new CommandBroker(TimeUnit.SECONDS.toNanos(commandTimeoutSeconds));
        thread.scheduleAtFixedRate(logged(this::checkQuiet), QUIET_CHECK_SECONDS, QUIET_CHECK_SECONDS,
                TimeUnit.SECONDS);
        thread.scheduleAtFixedRate(logged(() -> commands.expire(System.nanoTime())), EXPIRE_CHECK_SECONDS,
                EXPIRE_CHECK_SECONDS, TimeUnit.SECONDS);
        // The first run is at once, before any server connects: some may have run out while the hub was down
        thread.scheduleAtFixedRate(logged(this::endBans), 0, END_CHECK_SECONDS, TimeUnit.SECONDS);
        thread.scheduleAtFixedRate(logged(this::endMutes), 0, END_CHECK_SECONDS, TimeUnit.SECONDS);
    }

    /** A socket opened. Starts the handshake timeout. */
    public void opened(Connection connection) {
        thread.schedule(logged(() -> {
            if (connection.getState() == Connection.State.AWAITING_HANDSHAKE) {
                refuse(connection, Protocol.CLOSE_BAD_HANDSHAKE, "handshake_timeout",
                        "no handshake within " + HANDSHAKE_TIMEOUT_SECONDS + " s");
            }
        }), HANDSHAKE_TIMEOUT_SECONDS, TimeUnit.SECONDS);
    }

    /** A text frame arrived. */
    public void frame(Connection connection, String frame) {
        thread.execute(logged(() -> {
            switch (connection.getState()) {
                case AWAITING_HANDSHAKE:
                    handshake(connection, frame);
                    break;
                case ACTIVE:
                    String id = connection.getHandshake().getServer();
                    // Asked before receive, where any frame brings an unresponsive server back to the state it had.
                    // Unresponsive doesn't count as started: such a server missed every change made meanwhile
                    boolean wasStarted = roster.started().contains(id);
                    receive(connection, frame);
                    // A server that wasn't started before this frame and is now gets both whole lists
                    if (!wasStarted && roster.started().contains(id)) {
                        replayLists(id);
                    }
                    break;
                case CLOSING:
                    // Refused or timed out; the socket is closing
                    break;
            }
        }));
    }

    /** A binary frame arrived; the protocol forbids them. */
    public void binaryFrame(Connection connection) {
        thread.execute(logged(() -> {
            refuse(connection, Protocol.CLOSE_PROTOCOL_ERROR, "binary_frame", "binary frames are not allowed");
        }));
    }

    /**
     * A socket closed. If it was still the live connection for its server id, forgets it and marks the server
     * {@code offline} for the other game servers, as in PROTOCOL.md "Shutting down". Fails the commands still
     * waiting on it.
     */
    public void closed(Connection connection, int code) {
        thread.execute(logged(() -> {
            connection.setState(Connection.State.CLOSING);
            C2SHandshake handshake = connection.getHandshake();
            if (handshake != null && servers.remove(handshake.getServer(), connection)) {
                String id = handshake.getServer();
                LOG.info("{} disconnected with {}", handshake.getServer(), code);
                commands.fail(id, id + " went offline");
                if (roster.disconnected(id)) {
                    sendRelayed(relay.status(roster.entry(id)), connection);
                }
            }
        }));
    }

    /**
     * Sends a systemMessage to every connected game server, for a module. Safe from any thread: it only posts to the
     * hub thread.
     */
    public void systemMessage(String message, S2CSystemMessage.Kind kind) {
        thread.execute(logged(() -> {
            S2CSystemMessage frame = new S2CSystemMessage(message, kind);
            broadcast(frame, null);
        }));
    }

    /**
     * Sends a systemMessage to one game server only, for a module, such as the countdown before that server's
     * restart. A server that isn't connected misses it: nothing is kept for later. Safe from any thread: it only
     * posts to the hub thread.
     *
     * @param server the game server's id, for example {@code a5}.
     */
    public void systemMessageTo(String server, String message, S2CSystemMessage.Kind kind) {
        thread.execute(logged(() -> {
            Connection connection = servers.get(server);
            if (connection == null || connection.getState() != Connection.State.ACTIVE) {
                return;
            }
            S2CSystemMessage frame = new S2CSystemMessage(message, kind);
            connection.send(frame);
        }));
    }

    /**
     * Runs a module's task on the hub thread every period, the first time one period from now. An exception is logged
     * and the task keeps running.
     *
     * @return the task's handle; its cancel(false) stops it.
     */
    public ScheduledFuture<?> every(long period, TimeUnit unit, Runnable task) {
        return thread.scheduleAtFixedRate(logged(task), period, period, unit);
    }

    /**
     * Adds a module's handler, which gets every relayed frame from now on, on the hub thread. It must return at
     * once. Safe from any thread: it only posts to the hub thread.
     */
    public void onRelayed(Consumer<S2CRelayed> handler) {
        thread.execute(logged(() -> {
            dispatcher.add(handler);
        }));
    }

    /**
     * Reserves a server id for a module that sends chat, such as discord, so no game server can connect with it, as
     * in PROTOCOL.md "Server ids". A module calls it from its enable, which runs before the hub accepts
     * connections. Safe from any thread: it only posts to the hub thread.
     *
     * @param id the server id the module's frames carry.
     * @param name the name they carry as serverName, for example Discord.
     * @throws IllegalArgumentException if id isn't a valid server id.
     */
    public void claim(String id, String name) {
        if (!Protocol.SERVER_ID.matcher(id).matches()) {
            throw new IllegalArgumentException("Can't claim invalid server id " + id);
        }
        thread.execute(logged(() -> {
            claimed.put(id, name);
        }));
    }

    /**
     * Sends chat from a module, such as a line typed in Discord, to every game server and every module's handler,
     * as a chatMessage from the server id the module claimed. Safe from any thread: it only posts to the hub
     * thread.
     *
     * @param server the id the module claimed; chat under an id no module claimed is logged and dropped.
     * @param player the name to show, for example a Discord nickname.
     * @param senderId who sent it, for example a Discord user id.
     */
    public void chat(String server, String player, String senderId, String message) {
        thread.execute(logged(() -> {
            String name = claimed.get(server);
            if (name == null) {
                LOG.error("Dropped chat from {}: no module claimed that id", server);
                return;
            }
            S2CRelayed frame = relay.chat(server, name, player, senderId, message);
            sendRelayed(frame, null);
        }));
    }

    /**
     * What the hub knows about every game server now, for a module, such as Discord's /online. Safe from any
     * thread: it only posts to the hub thread.
     *
     * @return completed on the hub thread with every server in any state, sorted by id, each with its own copy of
     *         its players.
     */
    public CompletableFuture<List<S2CServerEntry>> serverList() {
        CompletableFuture<List<S2CServerEntry>> result = new CompletableFuture<>();
        thread.execute(logged(() -> {
            result.complete(roster.others(null));
        }));
        return result;
    }

    /**
     * Runs a module's task on the hub thread and gives back its answer, for work that touches what only the hub
     * thread may touch, such as reloading the modules' configs. The task must return at once, like every hub task.
     * Safe from any thread: it only posts to the hub thread.
     *
     * @return completed on the hub thread with what the task returned, or exceptionally with what it threw, so
     *         whoever waits is always answered.
     */
    public <T> CompletableFuture<T> call(Supplier<T> task) {
        CompletableFuture<T> result = new CompletableFuture<>();
        thread.execute(logged(() -> {
            try {
                result.complete(task.get());
            } catch (RuntimeException | Error e) {
                result.completeExceptionally(e);
            }
        }));
        return result;
    }

    /**
     * Sends a runCommand to one game server, for a module. Safe from any thread: it only posts to the hub thread.
     *
     * @param server the game server's id, for example {@code a5}.
     * @param name the command's name, which the server may map to its own command.
     * @param defaultCommand the console command to run if the server has no mapping for name; $args is replaced by
     *        args.
     * @param args joined with spaces in place of $args.
     * @return completed on the hub thread with the server's commandResult, or exceptionally with CommandFailed if
     *         the server isn't connected, is unresponsive, goes away or doesn't answer in time.
     */
    public CompletableFuture<C2SCommandResult> runCommand(String server, String name, String defaultCommand,
            List<String> args) {
        CompletableFuture<C2SCommandResult> result = new CompletableFuture<>();
        List<String> argsCopy = new ArrayList<>(args);
        thread.execute(logged(() -> {
            Connection connection = servers.get(server);
            if (connection == null || connection.getState() != Connection.State.ACTIVE) {
                result.completeExceptionally(new CommandFailed(server + " is not connected"));
                return;
            } else if (roster.entry(server).getState() == ServerState.UNRESPONSIVE) {
                result.completeExceptionally(new CommandFailed(server + " is unresponsive"));
                return;
            }
            String id = commands.start(server, System.nanoTime(), result);
            connection.send(new S2CRunCommand(id, name, defaultCommand, argsCopy));
        }));
        return result;
    }

    /**
     * Mutes or unmutes a player, for a module, such as Discord's /mute. Safe from any thread: it only posts to the
     * hub thread.
     *
     * @param target the player's Minecraft UUID, dashed.
     * @param muted true to mute, false to unmute.
     * @param seconds how long the mute lasts, or null for good and for an unmute.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with true if the mute list changed and false if it already was that way,
     *         or exceptionally with IllegalArgumentException if target isn't a dashed UUID.
     */
    public CompletableFuture<Boolean> mute(String target, boolean muted, Long seconds, String by) {
        CompletableFuture<Boolean> result = new CompletableFuture<>();
        thread.execute(logged(() -> {
            try {
                result.complete(setMuted(target, muted, by, seconds == null ? null : now() + seconds, "a module"));
            } catch (IllegalArgumentException e) {
                result.completeExceptionally(e);
            }
        }));
        return result;
    }

    /**
     * Bans a player on every game server, for a module, such as Discord's /ban, as in PROTOCOL.md "Bans". Safe from
     * any thread: it only posts to the hub thread.
     *
     * @param name the player's Minecraft name.
     * @param reason why, in one line.
     * @param seconds how long the ban lasts, or null for good.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with whether the ban list changed and the game servers that were told, or
     *         exceptionally with IllegalArgumentException if name is not a player name or reason is not a reason.
     */
    public CompletableFuture<BanResult> ban(String name, String reason, Long seconds, String by) {
        return call(() -> setBanned(name, true, reason, by, seconds == null ? null : now() + seconds, "a module"));
    }

    /**
     * Unbans a player on every game server, for a module, such as Discord's /unban, as in PROTOCOL.md "Bans". Safe
     * from any thread: it only posts to the hub thread.
     *
     * @param name the player's Minecraft name.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with whether the ban list changed and the game servers that were told, or
     *         exceptionally with IllegalArgumentException if name is not a player name.
     */
    public CompletableFuture<BanResult> pardon(String name, String by) {
        return call(() -> setBanned(name, false, "", by, null, "a module"));
    }

    /**
     * The ban list, for a module, such as Discord's /bans. Safe from any thread: it only posts to the hub thread.
     *
     * @return completed on the hub thread with every entry, banned and pardoned, sorted by name. A copy.
     */
    public CompletableFuture<List<Ban>> bans() {
        return call(() -> bans.list());
    }

    /**
     * Puts players on the whitelist of every game server, for a module, such as Discord's /whitelist add, as in
     * PROTOCOL.md "Whitelist". Safe from any thread: it only posts to the hub thread.
     *
     * @param names the players' Minecraft names.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with the names that were added and the game servers that were told, or
     *         exceptionally with IllegalArgumentException if one of the names is not a player name; then nobody is
     *         added.
     */
    public CompletableFuture<WhitelistResult> whitelist(List<String> names, String by) {
        List<String> namesCopy = new ArrayList<>(names);
        return call(() -> {
            List<String> added = whitelist.add(namesCopy, by, now());
            LOG.info("{} put {} on the whitelist", by, added);
            return new WhitelistResult(added, enforceWhitelist(added, false));
        });
    }

    /**
     * Takes players off the whitelist of every game server, for a module, such as Discord's /whitelist remove, as in
     * PROTOCOL.md "Whitelist". Safe from any thread: it only posts to the hub thread.
     *
     * @param names the players' Minecraft names.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with the names that were removed and the game servers that were told, or
     *         exceptionally with IllegalArgumentException if one of the names is not a player name; then nobody is
     *         removed.
     */
    public CompletableFuture<WhitelistResult> unwhitelist(List<String> names, String by) {
        List<String> namesCopy = new ArrayList<>(names);
        return call(() -> {
            List<String> removed = whitelist.remove(namesCopy, by, now());
            LOG.info("{} took {} off the whitelist", by, removed);
            return new WhitelistResult(removed, enforceWhitelist(removed, true));
        });
    }

    /**
     * The whitelist, for a module, such as Discord's /whitelist list. Safe from any thread: it only posts to the hub
     * thread.
     *
     * @return completed on the hub thread with every entry, on the list and removed, sorted by name. A copy.
     */
    public CompletableFuture<List<WhitelistEntry>> whitelist() {
        return call(() -> whitelist.list());
    }

    /**
     * Warns a player, for a module, such as Discord's /warn, as in PROTOCOL.md "Warns". The player is shown the warn
     * at once when they are on a running game server, and at their next join otherwise. Safe from any thread: it
     * only posts to the hub thread.
     *
     * @param name the player's Minecraft name.
     * @param reason why, in one line.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with the id of the game server that was asked to show the warn, or with
     *         null when the player is on none; or exceptionally with IllegalArgumentException if name is not a
     *         player name or reason is not a reason.
     */
    public CompletableFuture<String> warn(String name, String reason, String by) {
        return call(() -> addWarn(name, reason, by, "a module"));
    }

    /**
     * The warns one player was given, for a module, such as Discord's /warnings. Safe from any thread: it only posts
     * to the hub thread.
     *
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @return completed on the hub thread with every warn that player was given, told or not, the oldest first. A
     *         copy.
     */
    public CompletableFuture<List<Warn>> warnings(String name) {
        return call(() -> warns.of(name));
    }

    /** Sends a protocolError saying why, then closes with closeCode. */
    private void refuse(Connection connection, int closeCode, String code, String message) {
        if (connection.getState() == Connection.State.CLOSING || !connection.isOpen()) {
            return;
        }
        connection.setState(Connection.State.CLOSING);
        LOG.warn("Closing {} with {}: {}", connection.describe(), closeCode, message);
        connection.send(new ProtocolError(code, message));
        // No close reason: it is limited to 123 bytes, and the protocolError already says why
        connection.close(closeCode);
    }

    /** Sends a frame to every active game server except origin, or to every one if origin is null. */
    private void broadcast(Payload frame, Connection origin) {
        for (Connection other : servers.values()) {
            if (other != origin && other.getState() == Connection.State.ACTIVE) {
                other.send(frame);
            }
        }
    }

    /**
     * Sends a relayed frame to every active game server except origin, or to every one if origin is null. Every
     * relayed frame leaves the hub through here.
     */
    private void sendRelayed(S2CRelayed frame, Connection origin) {
        broadcast(frame, origin);
        dispatcher.dispatch(frame);
    }

    /**
     * Wraps a hub task so an exception or an Error is logged instead of silently lost by the executor, which would
     * also stop a repeating task for good.
     */
    private static Runnable logged(Runnable task) {
        return () -> {
            try {
                task.run();
            } catch (RuntimeException | Error e) {
                LOG.error("Hub task failed", e);
            }
        };
    }

    /**
     * A frame after the handshake. Acknowledges every event, as in PROTOCOL.md "Sequence numbers,
     * acknowledgements and replay". An event that isn't a duplicate is first relayed to every other game server,
     * and a {@code commandResult} completes the command it answers. Any valid frame counts as hearing from the
     * server and brings an {@code unresponsive} one back: the other servers are told its state again, unless the
     * frame is a {@code serverStatus} that tells them a new one itself. A {@code protocolError} from the client is
     * logged, since it means the hub sent a frame the client refused. Closes the connection after too many invalid
     * frames in a row.
     */
    private void receive(Connection connection, String frame) {
        Payload payload;
        try {
            payload = PayloadCodec.C2S.decode(frame);
        } catch (ProtocolException e) {
            if (connection.invalidFrame() >= MAX_INVALID_FRAMES) {
                refuse(connection, Protocol.CLOSE_PROTOCOL_ERROR, "protocol_error",
                        MAX_INVALID_FRAMES + " invalid frames in a row, last: " + e.getMessage());
            } else {
                LOG.warn("Invalid frame from {}: {}", connection.describe(), e.getMessage());
                connection.send(new ProtocolError("invalid_frame", e.getMessage()));
            }
            return;
        }
        connection.validFrame();
        String id = connection.getHandshake().getServer();
        // heard also records the time, so it runs on its own line and never behind an &&, which could skip it
        boolean back = roster.heard(id, System.nanoTime());
        if (back && !relaysOwnStatus(id, payload)) {
            sendRelayed(relay.status(roster.entry(id)), connection);
        }
        if (payload instanceof ProtocolError) {
            ProtocolError error = (ProtocolError) payload;
            LOG.warn("{} sent {}: {}", id, error.getCode(), error.getMessage());
        }
        if (!(payload instanceof C2SEvent)) {
            // heartbeat and protocolError aren't events, so no ack
            return;
        }
        C2SEvent event = (C2SEvent) payload;
        if (sequences.accept(id, event.getSeq()) && !mutedChat(id, event) && !hubOnlyStatus(id, event)
                && !badServerInfo(id, event)) {
            roster.update(id, event);
            S2CRelayed relayed = relay.relayed(roster.entry(id), event);
            if (relayed != null) {
                sendRelayed(relayed, connection);
            }
            if (event instanceof C2SMute) {
                mute(id, (C2SMute) event);
            }
            if (event instanceof C2SBan) {
                ban(id, (C2SBan) event);
            }
            if (event instanceof C2SWarn) {
                warn(id, (C2SWarn) event);
            }
            if (event instanceof C2SPlayerJoin) {
                C2SPlayerJoin join = (C2SPlayerJoin) event;
                tellUntold(id, join.getPlayer());
            }
            // The players who were on a server already when it connected come as one list, not as joins
            if (event instanceof C2SPlayerList) {
                C2SPlayerList list = (C2SPlayerList) event;
                for (PlayerInfo player : list.getPlayers()) {
                    tellUntold(id, player.getName());
                }
            }
            if (event instanceof C2SCommandResult) {
                commands.result(id, (C2SCommandResult) event);
            }
        }
        connection.send(new S2CAcknowledgement(sequences.last(id)));
    }

    /**
     * Runs every {@link #QUIET_CHECK_SECONDS} on the hub thread. Marks each server that sent no frame for
     * {@link Roster#QUIET_SECONDS} {@code unresponsive}, as in PROTOCOL.md "Keepalive", tells the other game
     * servers and fails the commands still waiting on it.
     */
    private void checkQuiet() {
        for (String id : roster.unresponsive(System.nanoTime())) {
            LOG.warn("{} unresponsive: no frame for {} s", id, Roster.QUIET_SECONDS);
            sendRelayed(relay.status(roster.entry(id)), servers.get(id));
            commands.fail(id, id + " is unresponsive");
        }
    }

    /**
     * Runs every {@link #END_CHECK_SECONDS} on the hub thread. Unbans the players whose ban has run out, on every
     * game server, as in PROTOCOL.md "Bans".
     */
    private void endBans() {
        for (String name : bans.expired(now())) {
            setBanned(name, false, "", "expired", null, "the hub");
        }
    }

    /**
     * Runs every {@link #END_CHECK_SECONDS} on the hub thread. Unmutes the players whose mute has run out, on every
     * game server, as in PROTOCOL.md "Mutes".
     */
    private void endMutes() {
        for (String uuid : mutes.expired(now())) {
            setMuted(uuid, false, "expired", null, "the hub");
        }
    }

    /** @return the time in seconds since the start of 1970, as the hub's lists keep it. */
    private static long now() {
        return System.currentTimeMillis() / 1000;
    }

    /** A staff member muted or unmuted a player in game, as in PROTOCOL.md "Mutes". */
    private void mute(String id, C2SMute event) {
        try {
            setMuted(event.getTarget(), event.isMuted(), event.getBy(), null, id);
        } catch (IllegalArgumentException e) {
            LOG.warn("Ignoring a mute from {}: target {} is not a UUID", id, event.getTarget());
        }
    }

    /**
     * A staff member banned or unbanned a player in game, as in PROTOCOL.md "Bans". A frame whose target, reason or
     * by the hub can't use is logged and ignored; it is still acknowledged, as every event is. The log never repeats
     * what the frame held, which can be any length.
     */
    private void ban(String id, C2SBan event) {
        try {
            setBanned(event.getTarget(), event.isBanned(), event.getReason(), staff(event.getBy()), null, id);
        } catch (IllegalArgumentException e) {
            LOG.warn("Ignoring a ban from {}: its target, reason or by is not valid", id);
        }
    }

    /**
     * A staff member warned a player in game, as in PROTOCOL.md "Warns". A frame whose target, reason or by the hub
     * can't use is logged and ignored; it is still acknowledged, as every event is. The log never repeats what the
     * frame held, which can be any length.
     */
    private void warn(String id, C2SWarn event) {
        try {
            addWarn(event.getTarget(), event.getReason(), staff(event.getBy()), id);
        } catch (IllegalArgumentException e) {
            LOG.warn("Ignoring a warn from {}: its target, reason or by is not valid", id);
        }
    }

    /**
     * Checks who a ban or a warn from a game server says did it. A frame's by is the console or a staff member's
     * UUID, as in PROTOCOL.md "Client → server"; it goes into a file and the log, so nothing else gets in.
     *
     * @param by what the frame's by field holds.
     * @return by as the hub keeps it: {@code console}, or the UUID in lower case.
     * @throws IllegalArgumentException if by is neither.
     */
    private static String staff(String by) {
        if ("console".equals(by)) {
            return by;
        }
        return Mutes.normalise(by);
    }

    /**
     * Mutes or unmutes a player, as in PROTOCOL.md "Mutes". A change goes to every game server, including the one
     * it came from; no change sends nothing.
     *
     * @param expires when the mute ends by itself, in seconds since the start of 1970, or null for never and for an
     *        unmute.
     * @param where who asked, for the log: a game server's id, or "a module".
     * @return true if the mute list changed.
     * @throws IllegalArgumentException if target isn't a dashed UUID.
     */
    private boolean setMuted(String target, boolean muted, String by, Long expires, String where) {
        String uuid = Mutes.normalise(target);
        boolean changed = mutes.set(uuid, muted, expires);
        if (changed) {
            LOG.info("{} {} {} on {}", by, muted ? "muted" : "unmuted", uuid, where);
            broadcast(new S2CMute(uuid, muted, by), null);
        }
        return changed;
    }

    /**
     * Bans or unbans a player, as in PROTOCOL.md "Bans". A change is saved and then enforced on every game server
     * that is running, including the one it came from; no change does nothing more.
     *
     * @param name the player's Minecraft name.
     * @param banned true to ban, false to unban.
     * @param reason why, in one line; an unban may leave it empty.
     * @param by who did it: a Minecraft UUID, {@code console} or a Discord user id.
     * @param expires when the ban ends by itself, in seconds since the start of 1970, or null for never and for an
     *        unban.
     * @param where who asked, for the log: a game server's id, or "a module".
     * @return whether the ban list changed, and the game servers that were told.
     * @throws IllegalArgumentException if name is not a player name or reason is not a reason.
     */
    private BanResult setBanned(String name, boolean banned, String reason, String by, Long expires, String where) {
        Bans.check(name, banned, reason);
        boolean changed;
        if (banned) {
            changed = bans.ban(name, roster.uuidOf(name), reason, by, now(), expires);
        } else {
            changed = bans.pardon(name);
        }
        // The saved entry, which for an unban is the pardoned one, or null for a player who was never banned
        Ban entry = bans.entry(name);
        Long end = entry == null ? null : entry.getExpires();
        if (!changed) {
            return new BanResult(false, end, Collections.emptyMap());
        }
        LOG.info("{} {} {} on {}: {}", by, banned ? "banned" : "unbanned", name, where, reason);
        return new BanResult(true, end, enforce(entry));
    }

    /**
     * Sends a game server the first command in its queue. When the server has answered, or there is no answer, passes
     * that on to whoever waits for it and sends the server its next command from the queue, if one waits.
     *
     * @param server the game server's id.
     * @param command the first command in that server's queue.
     */
    private void sendQueued(String server, CommandQueue.Waiting command) {
        runCommand(server, command.name, command.defaultCommand, command.args).whenComplete((answer, error) -> {
            CommandQueue.Waiting next = queue.done(server);
            if (next != null) {
                sendQueued(server, next);
            }
            if (error != null) {
                command.result.completeExceptionally(error);
            } else {
                command.result.complete(answer);
            }
        });
    }

    /**
     * Puts a command in a game server's queue, and sends it at once when nothing else is on its way to that server.
     *
     * @param server the game server's id.
     * @param name the command's name, which the server may map to its own command.
     * @param defaultCommand the console command to run if the server has no mapping for name.
     * @param args joined with spaces in place of $args.
     * @return completed with the server's answer to that command, or exceptionally when there is none.
     */
    private CompletableFuture<C2SCommandResult> queueCommand(String server, String name, String defaultCommand,
            List<String> args) {
        CompletableFuture<C2SCommandResult> answer = new CompletableFuture<>();
        CommandQueue.Waiting command = new CommandQueue.Waiting(name, defaultCommand, args, answer);
        if (queue.add(server, command)) {
            sendQueued(server, command);
        }
        return answer;
    }

    /**
     * Queues the command that enforces one entry of the ban list on a game server: {@code ban} with the name and the
     * reason, or {@code pardon} with the name for a pardoned entry, as in PROTOCOL.md "Bans".
     *
     * @param server the game server's id.
     * @param ban the entry: a ban, or a pardoned one.
     * @return completed with the server's answer to that command, or exceptionally when there is none.
     */
    private CompletableFuture<C2SCommandResult> queueBan(String server, Ban ban) {
        if (ban.isPardoned()) {
            return queueCommand(server, "pardon", "pardon $args", Collections.singletonList(ban.getName()));
        }
        String reason = ban.getReason();
        if (ban.getExpires() != null) {
            // The game's own ban knows no end, so the player is told in the reason
            reason += " (until " + BAN_END.format(Instant.ofEpochSecond(ban.getExpires())) + ")";
        }
        return queueCommand(server, "ban", "ban $args", Arrays.asList(ban.getName(), reason));
    }

    /**
     * Queues the command that enforces one entry of the ban list on every game server that is running now, as in
     * PROTOCOL.md "Bans". A server in any other state gets the whole list when it next reports {@code started}.
     *
     * @param ban the entry: a ban, or a pardoned one.
     * @return for each server the command was queued on, by server id and sorted: the future that gets that
     *         server's answer. Empty when no server is running.
     */
    private Map<String, CompletableFuture<C2SCommandResult>> enforce(Ban ban) {
        Map<String, CompletableFuture<C2SCommandResult>> answers = new TreeMap<>();
        for (String server : roster.started()) {
            answers.put(server, queueBan(server, ban));
        }
        return answers;
    }

    /** Runs the ban list and then the whitelist on one game server that has just reported {@code started}. */
    private void replayLists(String server) {
        replayBans(server);
        replayWhitelist(server);
    }

    /**
     * Runs the whole ban list on one game server, as in PROTOCOL.md "Bans": {@code ban} for every banned player and
     * {@code pardon} for every unbanned one, through that server's queue, so one command at a time. For a server
     * that has just reported {@code started}, which may have missed any number of changes. Nobody waits for the
     * answers: a game refuses to ban a player it has banned already, so most of them say "not ok".
     *
     * @param server the game server's id.
     */
    private void replayBans(String server) {
        List<Ban> list = bans.list();
        LOG.info("Running the ban list on {}: {} entries", server, list.size());
        for (Ban ban : list) {
            queueBan(server, ban);
        }
    }

    /**
     * Queues the command that puts one player on a game server's whitelist, or takes them off it, as in PROTOCOL.md
     * "Whitelist".
     *
     * @param server the game server's id.
     * @param name the player's Minecraft name.
     * @param removed true to take them off, false to put them on.
     * @return completed with the server's answer to that command, or exceptionally when there is none.
     */
    private CompletableFuture<C2SCommandResult> queueWhitelist(String server, String name, boolean removed) {
        List<String> args = Collections.singletonList(name);
        if (removed) {
            return queueCommand(server, "whitelistRemove", "whitelist remove $args", args);
        }
        return queueCommand(server, "whitelistAdd", "whitelist add $args", args);
    }

    /**
     * Queues the commands for players who were just added or removed on every game server that is running now. A
     * server in any other state gets the whole list when it next reports {@code started}.
     *
     * @param names the players' Minecraft names.
     * @param removed true if they were taken off the whitelist, false if they were put on it.
     * @return for each server, by server id and sorted: one future for each name, in the order of names, that gets
     *         that server's answer. Empty when names is empty or no server is running.
     */
    private Map<String, List<CompletableFuture<C2SCommandResult>>> enforceWhitelist(List<String> names,
            boolean removed) {
        Map<String, List<CompletableFuture<C2SCommandResult>>> answers = new TreeMap<>();
        if (names.isEmpty()) {
            return answers;
        }
        for (String server : roster.started()) {
            List<CompletableFuture<C2SCommandResult>> forServer = new ArrayList<>();
            for (String name : names) {
                forServer.add(queueWhitelist(server, name, removed));
            }
            answers.put(server, forServer);
        }
        return answers;
    }

    /**
     * Runs the whole whitelist on one game server, as {@link #replayBans} does with the bans. Names the hub doesn't
     * have, which someone added on that server by hand, are left alone.
     *
     * @param server the game server's id.
     */
    private void replayWhitelist(String server) {
        List<WhitelistEntry> list = whitelist.list();
        LOG.info("Running the whitelist on {}: {} entries", server, list.size());
        for (WhitelistEntry entry : list) {
            queueWhitelist(server, entry.getName(), entry.isRemoved());
        }
    }

    /**
     * Warns a player, as in PROTOCOL.md "Warns": records the warn and, when the player is on a running game server
     * now, has that server show it to them at once. Otherwise it waits for their next join.
     *
     * @param name the player's Minecraft name.
     * @param reason why, in one line.
     * @param by who did it: a Minecraft UUID, {@code console} or a Discord user id.
     * @param where who asked, for the log: a game server's id, or "a module".
     * @return the id of the game server that was asked to show the warn, or null when the player is on none.
     * @throws IllegalArgumentException if name is not a player name or reason is not a reason.
     */
    private String addWarn(String name, String reason, String by, String where) {
        Warn warn = warns.add(name, roster.uuidOf(name), reason, by, now());
        LOG.info("{} warned {} on {}: {}", by, name, where, reason);
        String server = roster.serverOf(name);
        if (server != null) {
            tell(server, warn);
        }
        return server;
    }

    /**
     * Shows a player one warn on the game server they are on, as in PROTOCOL.md "Warns": a {@code runCommand} named
     * {@code warn}, which a game runs as {@code tell} with the player's name and the line to show. When the server
     * answers that it did, the warn is marked as told. Any other answer, or none, leaves it waiting for the
     * player's next join: a game answers "not ok" when the player has just left.
     *
     * @param server the game server's id.
     * @param warn the warn, as {@link Warns#add} or {@link Warns#untold} gave it. Its own name goes to the game,
     *        never one from a frame: only that one was checked to be a player name.
     */
    private void tell(String server, Warn warn) {
        CompletableFuture<C2SCommandResult> sent = runCommand(server, "warn", "tell $args",
                Arrays.asList(warn.getName(), "You have been warned: " + warn.getReason()));
        sent.whenComplete((answer, error) -> {
            if (error == null && answer.isOk()) {
                warns.told(warn);
            }
        });
    }

    /**
     * Shows a player every warn they have not been shown yet, on the game server they have just joined, as in
     * PROTOCOL.md "Warns". Each one is marked as told when that server answers that it showed it.
     *
     * @param server the game server's id.
     * @param player the player's name as the game server's frame gave it. Only used to find their warns: what goes
     *        to the game is each warn's own name.
     */
    private void tellUntold(String server, String player) {
        for (Warn warn : warns.untold(player)) {
            tell(server, warn);
        }
    }

    /**
     * @return true if event is chat from a muted player, which the hub logs and doesn't relay, as in PROTOCOL.md
     * "Mutes". It means the client's copy of the mute list is behind.
     */
    private boolean mutedChat(String id, C2SEvent event) {
        if (!(event instanceof C2SChatMessage)) {
            return false;
        }
        C2SChatMessage chat = (C2SChatMessage) event;
        if (!(mutes.isMuted(chat.getSenderId()))) {
            return false;
        }
        LOG.info("Dropped chat from muted {} ({}) on {}: {}", chat.getPlayer(), chat.getSenderId(), id,
                chat.getMessage());
        return true;
    }

    /**
     * @return true if event is a {@code serverStatus} with a state only the hub sets, which the hub logs and
     * doesn't apply or relay, as in PROTOCOL.md "Field types". It is still acknowledged, so the client stops
     * resending it.
     */
    private boolean hubOnlyStatus(String id, C2SEvent event) {
        if (!(event instanceof C2SServerStatus)) {
            return false;
        }
        C2SServerStatus status = (C2SServerStatus) event;
        if (!status.getState().hubOnly()) {
            return false;
        }
        LOG.warn("Ignoring serverStatus {} from {}: only the hub sets it", status.getState(), id);
        return true;
    }

    /**
     * @return true if event is a {@code serverInfo} whose loader or Minecraft version breaks the rules in
     * PROTOCOL.md, which the hub logs and doesn't keep. It is still acknowledged. The log line leaves both values
     * out: they are whatever the client sent, up to a whole frame long.
     */
    private boolean badServerInfo(String id, C2SEvent event) {
        if (!(event instanceof C2SServerInfo)) {
            return false;
        }
        C2SServerInfo info = (C2SServerInfo) event;
        if (Protocol.LOADER.matcher(info.getLoader()).matches()
                && Protocol.MINECRAFT.matcher(info.getMinecraft()).matches()) {
            return false;
        }
        LOG.warn("Ignoring serverInfo from {}: its loader or Minecraft version is not valid", id);
        return true;
    }

    /**
     * @return true if payload is a {@code serverStatus} that {@link #receive} is about to apply and relay: one that
     * isn't a duplicate and doesn't carry a state only the hub sets. When such a frame is the one that brings an
     * {@code unresponsive} server back, the other servers need no {@code serverStatus} for the state it had before:
     * the frame's own state follows at once.
     */
    private boolean relaysOwnStatus(String id, Payload payload) {
        if (!(payload instanceof C2SServerStatus)) {
            return false;
        }
        C2SServerStatus status = (C2SServerStatus) payload;
        return !status.getState().hubOnly() && sequences.last(id) < status.getSeq();
    }

    /** The first frame. Accepts or refuses the handshake, as in PROTOCOL.md "Handshake". */
    private void handshake(Connection connection, String frame) {
        // Before the decode: a handshake from another version may hold other fields, which the decode would refuse
        // with 4000 before the versions could be compared. Nothing from the frame but the number goes in the text
        Integer version = PayloadCodec.handshakeVersion(frame);
        if (version != null && version != Protocol.VERSION) {
            refuse(connection, Protocol.CLOSE_BAD_VERSION, "unsupported_version",
                    "hub uses version " + Protocol.VERSION + ", the client uses " + version);
            return;
        }

        Payload payload;
        try {
            payload = PayloadCodec.C2S.decode(frame);
        } catch (ProtocolException e) {
            // Never e.getMessage() here: it quotes the frame, and a handshake frame holds the token
            refuse(connection, Protocol.CLOSE_BAD_HANDSHAKE, "bad_handshake",
                    "not a valid handshake for protocol version " + Protocol.VERSION
                            + "; the mod and the hub must be the same release");
            return;
        }
        if (!(payload instanceof C2SHandshake)) {
            refuse(connection, Protocol.CLOSE_BAD_HANDSHAKE, "bad_handshake",
                    "expected handshake, got " + payload.type());
            return;
        }

        C2SHandshake handshake = (C2SHandshake) payload;
        String id = handshake.getServer();
        if (handshake.getState().hubOnly()) {
            refuse(connection, Protocol.CLOSE_BAD_HANDSHAKE, "bad_handshake",
                    "client sent hub-only state " + handshake.getState());
            return;
        }
        if (!Protocol.SERVER_ID.matcher(id).matches()) {
            refuse(connection, Protocol.CLOSE_BAD_SERVER_ID, "bad_server_id", "invalid server id " + id);
            return;
        }
        if (claimed.containsKey(id)) {
            refuse(connection, Protocol.CLOSE_BAD_SERVER_ID, "bad_server_id",
                    "server id " + id + " is claimed by a module");
            return;
        }
        if (!MessageDigest.isEqual(token, handshake.getToken().getBytes(StandardCharsets.UTF_8))) {
            refuse(connection, Protocol.CLOSE_BAD_TOKEN, "bad_token", "wrong token for " + id);
            return;
        }
        if (handshake.getVersion() != Protocol.VERSION) {
            refuse(connection, Protocol.CLOSE_BAD_VERSION, "unsupported_version",
                    "hub uses version " + Protocol.VERSION + ", " + id + " uses " + handshake.getVersion());
            return;
        }

        connection.setHandshake(handshake);
        connection.setState(Connection.State.ACTIVE);
        roster.connected(handshake, System.nanoTime());
        Connection old = servers.put(id, connection);
        if (old != null) {
            refuse(old, Protocol.CLOSE_REPLACED, "replaced", "replaced by a newer connection for " + id);
        }
        // The other servers last saw this one offline or unresponsive, or never saw it, as after a hub restart
        sendRelayed(relay.status(roster.entry(id)), connection);
        // lastSeq lets the client resend what the hub missed; servers is every other game server's current
        // state
        connection
                .send(new S2CHandshakeAccepted(Protocol.VERSION, session, sequences.resume(id, handshake.getSession()),
                        roster.others(id)));
        // Replay what the client missed while it was away, as in PROTOCOL.md "Replay to the client". A first
        // connection sends hubSession 0 and a restarted hub has a new session, so neither replays
        if (handshake.getHubSession() == session) {
            for (S2CRelayed missed : relay.missed(id, handshake.getLastRelayed())) {
                connection.send(missed);
            }
        }
        // Replaces the client's copy, so it can stop a muted player's chat on its own server
        connection.send(new S2CMuteList(mutes.list()));
        LOG.info("{} ({}) connected from {}", id, handshake.getName(), connection.remoteAddress());
        // A server that connects already started may have missed any number of changes, also after a reconnect
        if (handshake.getState() == ServerState.STARTED) {
            replayLists(id);
        }
    }
}
