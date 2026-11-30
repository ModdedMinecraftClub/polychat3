package club.moddedminecraft.polychat3.server.modules.restarts;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerStatus;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CSystemMessage;
import club.moddedminecraft.polychat3.server.module.Module;
import club.moddedminecraft.polychat3.server.module.ModuleContext;

/**
 * Restarts each game server listed in config/restarts.jsonc every so many hours, after a countdown that only the
 * players on that server see. It only stops the server: starting it again is the job of a script on the server's
 * own machine.
 */
public class RestartsModule implements Module {
    private static final Logger LOG = LoggerFactory.getLogger(RestartsModule.class);

    private ModuleContext context;
    /**
     * One clock for each scheduled server, by server id. Filled in enable, before the hub takes connections, and
     * only used on the hub thread after that.
     */
    private final Map<String, RestartClock> clocks = new HashMap<>();
    /** The timer that asks every clock what is due, once a second; null until enable starts it. */
    private ScheduledFuture<?> timer;

    @Override
    public String id() {
        return "restarts";
    }

    @Override
    public void enable(ModuleContext context) throws Exception {
        RestartsConfig config = context.config(RestartsConfig.class);
        config.validate();
        this.context = context;
        for (RestartSchedule server : config.getServers()) {
            clocks.put(server.getId(),
                    new RestartClock(Math.round(server.getEveryHours() * 3600), config.getWarningSeconds()));
        }
        context.onRelayed(this::relayed);
        timer = context.every(1, TimeUnit.SECONDS, this::tick);
    }

    @Override
    public void disable() {
        if (timer != null) {
            timer.cancel(false);
        }
    }

    /**
     * Gets every relayed frame, on the hub thread, and passes a scheduled server's change of state to its clock.
     * Every other frame, and the state of a server that isn't scheduled, is left alone.
     */
    private void relayed(S2CRelayed frame) {
        if (frame instanceof S2CServerStatus) {
            S2CServerStatus status = (S2CServerStatus) frame;
            RestartClock clock = clocks.get(status.getServer());
            if (clock == null) {
                return;
            }
            clock.status(status.getState(), now());
        }
    }

    /**
     * Asks every clock what is due now, and does it: a warning goes to that server's players only, a stop is the
     * same command /restart runs. Run by the timer once a second, on the hub thread.
     */
    private void tick() {
        long now = now();
        for (Map.Entry<String, RestartClock> entry : clocks.entrySet()) {
            String server = entry.getKey();
            RestartClock clock = entry.getValue();
            RestartClock.Action action = clock.tick(now);
            if (action == RestartClock.Action.WARN) {
                context.systemMessageTo(server, RestartFormats.warning(clock.secondsLeft(now)),
                        S2CSystemMessage.Kind.RESTART);
            }
            if (action == RestartClock.Action.STOP) {
                context.runCommand(server, "restart", "stop", Collections.emptyList())
                        .whenComplete((result, error) -> stopped(server, result, error));
            }
        }
    }

    /**
     * Logs how the stop for a server's restart went. A stop that failed is not tried again: the server's clock
     * ended when the stop was asked for, and starts again when the server next reports started.
     *
     * @param result the server's answer; null when there is an error.
     * @param error why there is no answer; null when there is one.
     */
    private static void stopped(String server, C2SCommandResult result, Throwable error) {
        if (error != null) {
            LOG.warn("Couldn't stop {} for its scheduled restart: {}", server, error.getMessage());
        } else if (!result.isOk()) {
            LOG.warn("{} refused the stop for its scheduled restart: {}", server, result.getOutput());
        } else {
            LOG.info("Stopped {} for its scheduled restart", server);
        }
    }

    /**
     * The time the clocks are given: whole seconds on the hub's own clock. It only means something next to
     * another value from here, never as a date.
     */
    private static long now() {
        return TimeUnit.NANOSECONDS.toSeconds(System.nanoTime());
    }
}
