package club.moddedminecraft.polychat3.server.modules.restarts;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import club.moddedminecraft.polychat3.core.payloads.ServerState;

/**
 * One scheduled server's clock: when its restart is due, which warnings its players have had, and what to do now.
 * It never reads a clock itself: every method is given the time, in whole seconds on the hub's own clock, so a
 * test need not wait. Hub thread only.
 */
final class RestartClock {
    /** What tick asks its caller to do. */
    enum Action {
        /** Nothing is due. */
        NOTHING,
        /** Tell the server's players how long is left; secondsLeft gives the time. */
        WARN,
        /** Stop the server now. */
        STOP
    }

    /** Says how long the server runs until its next restart. */
    private final RestartSchedule schedule;
    /** Seconds before a restart at which players are told, largest first. */
    private final List<Integer> marks;
    /** True while the last state heard is started, so false while the server is offline or unresponsive. */
    private boolean up;
    /** When the restart is due. Null while the server has no clock: before its first started and after a stop. */
    private Long deadline;
    /** Index in marks of the next warning to give. */
    private int next;

    /**
     * @param schedule when the server is restarted.
     * @param warnings seconds before a restart at which players are told, in any order.
     */
    RestartClock(RestartSchedule schedule, List<Integer> warnings) {
        this.schedule = schedule;
        this.marks = new ArrayList<>(warnings);
        this.marks.sort(Collections.reverseOrder());
    }

    /**
     * Says whether a clock made from this schedule and these warnings would count exactly as this one does. A reload
     * of the config keeps such a clock, and with it the time the server has already run, and only makes a new one
     * for a server whose schedule changed.
     *
     * @param schedule when the server is restarted.
     * @param warnings seconds before a restart at which players are told, in any order.
     */
    boolean sameSchedule(RestartSchedule schedule, List<Integer> warnings) {
        List<Integer> sorted = new ArrayList<>(warnings);
        sorted.sort(Collections.reverseOrder());
        return this.schedule.sameTimes(schedule) && marks.equals(sorted);
    }

    /**
     * Takes in a state the server reported, or one the hub gave it.
     *
     * Started gives a server without a clock a new one, that ends at the next restart its schedule gives. A server that is started again after
     * offline or unresponsive keeps its clock, since it never stopped, but gets at least its longest warning, so
     * its players are never stopped without a countdown. Offline and unresponsive keep the clock. Every other
     * state means the server stopped or is starting, and ends the clock.
     *
     * @param now the time on the hub's own clock, in whole seconds, as every other method takes it.
     * @param date the date and time at that same moment, for a schedule with times of day.
     */
    void status(ServerState state, long now, ZonedDateTime date) {
        if (state == ServerState.STARTED) {
            if (deadline == null) {
                deadline = now + schedule.secondsToRun(date, longestWarning());
                next = 0;
            } else if (!up) {
                // It never stopped, so the clock stays, but its players get a whole countdown
                deadline = Math.max(deadline, now + longestWarning());
                next = 0;
            }
            up = true;
        } else if (state == ServerState.OFFLINE || state == ServerState.UNRESPONSIVE) {
            up = false;
        } else {
            up = false;
            deadline = null;
        }
    }

    /**
     * Says what is due now. The module calls it about once a second for each scheduled server.
     *
     * Nothing is due for a server that isn't up or has no clock. When the restart time has come it ends the clock,
     * so STOP is given once. Before that it gives WARN when one or more warnings came due since the last call:
     * once however many, so a server whose clock starts inside its warnings is told once, not once for each.
     */
    Action tick(long now) {
        if (!up || deadline == null) {
            return Action.NOTHING;
        }
        if (now >= deadline) {
            // Ended first, so the next tick has nothing to stop
            deadline = null;
            return Action.STOP;
        }
        // Moves past every warning that is due, so several due at once are one warning
        boolean crossed = false;
        while (next < marks.size() && secondsLeft(now) <= marks.get(next)) {
            next++;
            crossed = true;
        }
        return crossed ? Action.WARN : Action.NOTHING;
    }

    /**
     * Seconds until the restart, for a warning's text.
     *
     * @return 0 if the restart is overdue or the server has no clock.
     */
    long secondsLeft(long now) {
        if (deadline == null) {
            return 0;
        }
        return Math.max(0, deadline - now);
    }

    /** The longest warning in seconds, or 0 if there are no warnings. */
    private long longestWarning() {
        return marks.isEmpty() ? 0 : marks.get(0);
    }
}
