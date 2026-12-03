package club.moddedminecraft.polychat3.server.modules.broadcasts;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import club.moddedminecraft.polychat3.core.payloads.s2c.S2CSystemMessage;
import club.moddedminecraft.polychat3.server.module.Module;
import club.moddedminecraft.polychat3.server.module.ModuleContext;

/** Sends each message in config/broadcasts.jsonc in turn, one every interval, to every game server. */
public class BroadcastsModule implements Module {
    private ModuleContext context;
    private List<String> messages;
    /** Index of the next message to send. Hub thread only. */
    private int next;
    /** The interval the timer runs at, in minutes. Hub thread only after enable. */
    private int intervalMinutes;
    /**
     * The repeating timer, so disable can stop it; null until enable starts it. Reload makes it again on the hub
     * thread when the interval changes, and disable reads it on the thread that stops the hub.
     */
    private volatile ScheduledFuture<?> timer;

    @Override
    public String id() {
        return "broadcasts";
    }

    @Override
    public void enable(ModuleContext context) throws Exception {
        BroadcastsConfig config = context.config(BroadcastsConfig.class);
        config.validate();
        this.context = context;
        this.messages = config.getMessages();
        this.intervalMinutes = config.getIntervalMinutes();
        timer = context.every(intervalMinutes, TimeUnit.MINUTES, this::broadcast);
    }

    @Override
    public void disable() {
        if (timer != null) {
            timer.cancel(false);
        }
    }

    /**
     * Reads config/broadcasts.jsonc again and uses it from now on. The turn carries on where it was, or goes back
     * to the first message when the new list is too short for that. A new interval starts the timer again, so the
     * next message comes one whole new interval after the reload. Every setting is in use at once, so nothing waits
     * for a restart of the hub.
     */
    @Override
    public List<String> reload() throws Exception {
        BroadcastsConfig config = context.config(BroadcastsConfig.class);
        config.validate();
        messages = config.getMessages();
        if (next >= messages.size()) {
            next = 0;
        }
        if (intervalMinutes != config.getIntervalMinutes()) {
            timer.cancel(false);
            intervalMinutes = config.getIntervalMinutes();
            timer = context.every(intervalMinutes, TimeUnit.MINUTES, this::broadcast);
        }
        return Collections.emptyList();
    }

    /** Sends the next message, then moves on; after the last, back to the first. Runs on the hub thread. */
    private void broadcast() {
        context.systemMessage(messages.get(next), S2CSystemMessage.Kind.BROADCAST);
        next = (next + 1) % messages.size();
    }
}
