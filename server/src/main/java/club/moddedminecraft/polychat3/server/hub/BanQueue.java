package club.moddedminecraft.polychat3.server.hub;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;

/**
 * The ban and pardon commands waiting for each game server, as in PROTOCOL.md "Bans". A server gets them one at a
 * time, the next when the one before has its answer: a game may look a name up on the internet before it answers,
 * and a list replayed all at once would stall it. Also keeps them in order, so an unban made during a replay runs
 * after the replayed ban. Sends nothing itself: the caller sends what this class hands it. Only used on the hub
 * thread.
 */
final class BanQueue {
    /**
     * By server id: the commands for that server, oldest first. The first one has been sent and waits for its
     * answer; the others wait for their turn.
     */
    private final Map<String, Deque<Waiting>> queues = new HashMap<>();

    /**
     * Puts a command at the end of a server's queue.
     *
     * @param server the game server's id.
     * @return true if nothing was waiting for that server, so the caller sends this command now; false if it must
     *         wait for its turn, which {@link #done} gives it.
     */
    boolean add(String server, Waiting command) {
        Deque<Waiting> queue = queues.get(server);
        if (queue == null) {
            queue = new ArrayDeque<>();
            queues.put(server, queue);
        }
        boolean idle = queue.isEmpty();
        queue.addLast(command);
        return idle;
    }

    /**
     * The command a server was sent has its answer, or failed. Takes it off the queue.
     *
     * @param server the game server's id.
     * @return the next command for that server, for the caller to send now, or null when none waits.
     */
    Waiting done(String server) {
        Deque<Waiting> queue = queues.get(server);
        if (queue == null) {
            return null;
        }
        queue.poll();
        return queue.peekFirst();
    }

    /** One command for one game server: the entry to enforce there, and where the server's answer goes. */
    static final class Waiting {
        final Ban ban;
        final CompletableFuture<C2SCommandResult> result;

        /**
         * @param ban the entry: a ban to run {@code ban} for, or a pardoned one to run {@code pardon} for.
         * @param result completed with the server's answer, or exceptionally when there is none.
         */
        Waiting(Ban ban, CompletableFuture<C2SCommandResult> result) {
            this.ban = ban;
            this.result = result;
        }
    }
}
