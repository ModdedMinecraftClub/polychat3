package club.moddedminecraft.polychat3.server.modules.restarts;

import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import club.moddedminecraft.polychat3.core.Protocol;

/**
 * One entry of servers in config/restarts.jsonc: a game server to restart, and when: either every so many hours
 * after it started, or at fixed times of day.
 */
public class RestartSchedule {
    /** The longest time between two restarts, 30 days. A larger number is far more likely a typing mistake. */
    static final double MAX_HOURS = 720;
    /** The shortest time between two restarts, one minute. Less would stop a server almost as soon as it starts. */
    static final double MIN_HOURS = 1.0 / 60;

    //These match the exact names in the jsonc config
    private String id;
    private double every_hours;
    private List<String> at;

    /** The server's id, the one it connects to the hub with, for example a5. */
    public String getId() {
        return id;
    }

    /** Hours the server runs before it is restarted, 0 if it hasTimes. May have a fraction: 0.5 is half an hour. */
    public double getEveryHours() {
        return every_hours;
    }

    /** Whether the server is restarted at fixed times of day, so by getTimes and not by getEveryHours. */
    boolean hasTimes() {
        return at != null && !at.isEmpty();
    }

    /**
     * The times of day the server is restarted at, in the order of the file. Only for a server that hasTimes.
     *
     * @throws IllegalArgumentException if one of them isn't a time such as 02:00 or 18:30.
     */
    List<LocalTime> getTimes() {
        List<LocalTime> times = new ArrayList<>();
        for (String text : at) {
            if (text == null) {
                throw new IllegalArgumentException("at for " + id + " must hold times such as 02:00, has null");
            }
            try {
                times.add(LocalTime.parse(text));
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "at for " + id + " must hold times such as 02:00, has " + text);
            }
        }
        return times;
    }

    /**
     * How long the server runs from now until its next restart.
     *
     * @param date the date and time now, in the time zone the times of day are meant in.
     * @param atLeast the least number of seconds to leave before one of the times of day; every_hours ignores it.
     */
    long secondsToRun(ZonedDateTime date, long atLeast) {
        if (hasTimes()) {
            return new RestartTimes(getTimes()).secondsUntilNext(date, atLeast);
        }
        return Math.round(getEveryHours() * 3600);
    }

    /** Whether the other entry restarts its server at the same times as this one. The ids are not compared. */
    boolean sameTimes(RestartSchedule other) {
        if (hasTimes() != other.hasTimes()) {
            return false;
        }
        return hasTimes() ? getTimes().equals(other.getTimes()) : getEveryHours() == other.getEveryHours();
    }

    /**
     * @throws IllegalArgumentException if the id is missing or isn't a valid server id, if the entry has both
     *         every_hours and at, or if the one it has is wrong: a text in at that isn't a time of day, or an
     *         every_hours that is missing, not a number, less than MIN_HOURS or more than MAX_HOURS.
     */
    void validate() {
        if (getId() == null || !Protocol.SERVER_ID.matcher(getId()).matches()) {
            throw new IllegalArgumentException(
                    "servers needs an id of 1 to 16 lowercase letters, digits, _ or -, has " + id);
        }
        if (hasTimes()) {
            if (getEveryHours() != 0) {
                throw new IllegalArgumentException(id + " has both every_hours and at, and may only have one");
            }
            // Refuses a text that isn't a time
            getTimes();
            return;
        }
        if (!(getEveryHours() >= MIN_HOURS && getEveryHours() <= MAX_HOURS)) {
            throw new IllegalArgumentException("every_hours for " + id + " must be at least one minute and at most "
                    + MAX_HOURS + " hours, is " + every_hours);
        }
    }
}
