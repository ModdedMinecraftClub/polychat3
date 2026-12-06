package club.moddedminecraft.polychat3.server.hub;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import org.java_websocket.WebSocket;

import club.moddedminecraft.polychat3.core.payloads.Payload;
import club.moddedminecraft.polychat3.core.payloads.PayloadCodec;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;
import club.moddedminecraft.polychat3.server.net.Connection;

/**
 * Game server {@code a5} for tests that send a real hub frames: a socket that is open and only records what the hub
 * sends it. No network and no game.
 */
final class RecordingServer {
    /** Frames the hub handed to the socket. Filled on the hub thread, read by the test. */
    private final List<String> sent = new CopyOnWriteArrayList<>();
    private Connection connection;

    /** Connects in state started. */
    Connection connect(Hub hub) {
        return connect(hub, "started");
    }

    /** Sends the hub a handshake with that state, which the hub accepts: its token must be {@code token}. */
    Connection connect(Hub hub, String state) {
        WebSocket socket = (WebSocket) Proxy.newProxyInstance(WebSocket.class.getClassLoader(),
                new Class<?>[] { WebSocket.class }, (proxy, method, args) -> {
                    if (method.getName().equals("send") && args != null && args[0] instanceof String) {
                        sent.add((String) args[0]);
                    }
                    return method.getName().equals("isOpen") ? Boolean.TRUE : null;
                });
        connection = new Connection(socket);
        hub.frame(connection, "{\"type\":\"handshake\",\"version\":1,\"server\":\"a5\",\"name\":\"All the Mods 5\","
                + "\"token\":\"token\",\"session\":1793130000000,\"state\":\"" + state + "\",\"colour\":\"yellow\","
                + "\"address\":\"a5.example.net\",\"maxPlayers\":40,\"hubSession\":0,\"lastRelayed\":0}");
        return connection;
    }

    /** Sends the hub a frame from this server, after {@link #connect}. */
    void send(Hub hub, Payload payload) {
        hub.frame(connection, PayloadCodec.encode(payload));
    }

    /** @return every runCommand the hub has sent this server so far, in order. */
    List<S2CRunCommand> commands() throws Exception {
        List<S2CRunCommand> commands = new ArrayList<>();
        for (String frame : sent) {
            Payload payload = PayloadCodec.S2C.decode(frame);
            if (payload instanceof S2CRunCommand) {
                commands.add((S2CRunCommand) payload);
            }
        }
        return commands;
    }

    /** @return true if the hub has sent this server a frame of that type. */
    boolean sentOne(String type) {
        for (String frame : sent) {
            if (frame.startsWith("{\"type\":\"" + type + "\"")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Waits until the hub thread has done everything the frames so far led to. Twice, because a ban or a warn only
     * posts its runCommand to the hub thread, behind whatever the test posted meanwhile.
     */
    static void settle(Hub hub) throws Exception {
        await(hub.call(() -> ""));
        await(hub.call(() -> ""));
    }

    /** @return the future's value. The wait is short, so a call that never answers fails fast. */
    static <T> T await(CompletableFuture<T> future) throws Exception {
        return future.get(2, TimeUnit.SECONDS);
    }
}
