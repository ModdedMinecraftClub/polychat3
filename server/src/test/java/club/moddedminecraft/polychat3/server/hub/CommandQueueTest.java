package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

/** One command at a time for each game server, in the order they were added. */
class CommandQueueTest {
    private final CommandQueue queue = new CommandQueue();

    private static CommandQueue.Waiting command(String name) {
        return new CommandQueue.Waiting("pardon", "pardon $args", Collections.singletonList(name),
                new CompletableFuture<>());
    }

    @Test
    void theFirstCommandForAServerIsSentAtOnce() {
        assertTrue(queue.add("a5", command("Steve")));
    }

    @Test
    void aCommandWaitsWhileAnotherIsOnItsWay() {
        queue.add("a5", command("Steve"));
        assertFalse(queue.add("a5", command("Alex")));
        assertFalse(queue.add("a5", command("Zed")));
    }

    @Test
    void doneHandsOverTheNextInTheOrderTheyWereAdded() {
        CommandQueue.Waiting alex = command("Alex");
        CommandQueue.Waiting zed = command("Zed");
        queue.add("a5", command("Steve"));
        queue.add("a5", alex);
        queue.add("a5", zed);
        assertSame(alex, queue.done("a5"));
        assertSame(zed, queue.done("a5"));
        assertNull(queue.done("a5"), "Zed was the last");
    }

    @Test
    void theNextCommandStaysAtTheFrontUntilItIsDoneToo() {
        CommandQueue.Waiting alex = command("Alex");
        queue.add("a5", command("Steve"));
        queue.add("a5", alex);
        assertSame(alex, queue.done("a5"));
        assertFalse(queue.add("a5", command("Zed")), "Alex is on its way");
    }

    @Test
    void anEmptiedQueueSendsAtOnceAgain() {
        queue.add("a5", command("Steve"));
        assertNull(queue.done("a5"));
        assertTrue(queue.add("a5", command("Alex")));
    }

    @Test
    void everyServerHasItsOwnQueue() {
        CommandQueue.Waiting alex = command("Alex");
        queue.add("a5", command("Steve"));
        assertTrue(queue.add("gtnh", command("Steve")), "nothing is on its way to gtnh");
        queue.add("a5", alex);
        assertNull(queue.done("gtnh"));
        assertSame(alex, queue.done("a5"));
    }

    @Test
    void doneForAServerThatNeverHadACommandIsNothing() {
        assertNull(queue.done("a5"));
    }

    @Test
    void doneOnAnEmptyQueueIsNothing() {
        queue.add("a5", command("Steve"));
        assertNull(queue.done("a5"));
        assertNull(queue.done("a5"), "a second done has nothing to take off");
    }
}
