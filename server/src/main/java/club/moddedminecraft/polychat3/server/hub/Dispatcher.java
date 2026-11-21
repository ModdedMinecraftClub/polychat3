package club.moddedminecraft.polychat3.server.hub;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;

/** Tells the modules about every relayed frame. Only used on the hub thread. */
final class Dispatcher {
    private static final Logger LOG = LoggerFactory.getLogger(Dispatcher.class);
    /** The modules' handlers, in the order they were added. */
    private final List<Consumer<S2CRelayed>> handlers = new ArrayList<>();

    /** Adds a handler, which gets every relayed frame from now on. */
    void add(Consumer<S2CRelayed> handler) {
        handlers.add(handler);
    }

    /**
     * Calls every handler with the frame, in the order they were added. A handler that throws is logged and the
     * rest still run, so one module can't stop another, or the hub, from handling the frame.
     */
    void dispatch(S2CRelayed frame) {
        for (Consumer<S2CRelayed> handler : handlers) {
            try {
                handler.accept(frame);
            } catch (RuntimeException e) {
                LOG.error("A module's handler failed on {}", frame.type(), e);
            }
        }
    }
}