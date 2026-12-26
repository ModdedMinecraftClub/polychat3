package club.moddedminecraft.polychat3.server.modules.restarts;

import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * The times of day one server is restarted at, for example 02:00, 06:00 and 10:00. It never reads a clock itself:
 * it is given the date and time, so a test need not wait.
 */
final class RestartTimes {
    /** In any order, never empty. */
    private final List<LocalTime> times;

    /** @param times the times of day, in any order; at least one. */
    RestartTimes(List<LocalTime> times) {
        this.times = times;
    }

    /**
     * How long it is until the next restart.
     *
     * @param now the date and time now, in the time zone the times of day are meant in.
     * @param atLeast the least number of seconds to leave, so a server that starts just before one of its times
     *        waits for the next one and its players get a whole countdown.
     * @return the seconds from now until the first of the times that is at least that far away, today or later.
     */
    long secondsUntilNext(ZonedDateTime now, long atLeast) {
        ZonedDateTime earliest = now.plusSeconds(atLeast);
        long shortest = Long.MAX_VALUE;
        for (LocalTime time : times) {
            ZonedDateTime candidate = now.with(time);
            // Passed today, or too close: the same time on a later day
            while (candidate.isBefore(earliest)) {
                candidate = candidate.plusDays(1);
            }
            long seconds = candidate.toEpochSecond() - now.toEpochSecond();
            if (seconds < shortest) {
                shortest = seconds;
            }
        }
        return shortest;
    }
}
