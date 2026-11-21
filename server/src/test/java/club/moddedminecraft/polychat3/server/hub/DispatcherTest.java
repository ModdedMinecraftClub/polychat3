package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.s2c.S2CChatMessage;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;

/** Which handlers get a frame, in what order, and what a throwing one does to the rest. */
class DispatcherTest {
    private final Dispatcher dispatcher = new Dispatcher();
    /** What the handlers saw, as "handler:message", in the order they were called. */
    private final List<String> seen = new ArrayList<>();

    @Test
    void noHandlersIsFine() {
        dispatcher.dispatch(chat("hello"));
    }

    @Test
    void everyHandlerGetsTheFrameInTheOrderAdded() {
        dispatcher.add(frame -> record("first", frame));
        dispatcher.add(frame -> record("second", frame));

        dispatcher.dispatch(chat("hello"));

        assertEquals(Arrays.asList("first:hello", "second:hello"), seen);
    }

    @Test
    void aHandlerGetsOnlyTheFramesAfterItWasAdded() {
        dispatcher.dispatch(chat("early"));
        dispatcher.add(frame -> record("late", frame));

        dispatcher.dispatch(chat("hello"));

        assertEquals(Collections.singletonList("late:hello"), seen);
    }

    @Test
    void aThrowingHandlerDoesNotStopTheRest() {
        dispatcher.add(frame -> record("first", frame));
        dispatcher.add(frame -> {
            throw new IllegalStateException("handler failed on purpose");
        });
        dispatcher.add(frame -> record("third", frame));

        // Must not throw: the hub still has to acknowledge the event
        dispatcher.dispatch(chat("hello"));

        assertEquals(Arrays.asList("first:hello", "third:hello"), seen);
    }

    @Test
    void aThrowingHandlerStillGetsTheNextFrame() {
        dispatcher.add(frame -> {
            record("flaky", frame);
            if (seen.size() == 1) {
                throw new IllegalStateException("handler failed on purpose");
            }
        });

        dispatcher.dispatch(chat("one"));
        dispatcher.dispatch(chat("two"));

        assertEquals(Arrays.asList("flaky:one", "flaky:two"), seen);
    }

    private void record(String handler, S2CRelayed frame) {
        seen.add(handler + ":" + ((S2CChatMessage) frame).getMessage());
    }

    private static S2CChatMessage chat(String message) {
        return new S2CChatMessage("a5", "All the Mods 5", 1, "Steve", "ec561538-f3fd-461d-aff5-086b22154bce", message);
    }
}
