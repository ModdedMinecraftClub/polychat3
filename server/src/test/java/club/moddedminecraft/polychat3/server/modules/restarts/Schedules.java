package club.moddedminecraft.polychat3.server.modules.restarts;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import com.google.gson.Gson;

/** Entries of config/restarts.jsonc for the tests, read from JSON as the real ones are. */
final class Schedules {
    /** Nine in the morning on 26 December 2026 in London. */
    static final ZonedDateTime NINE = ZonedDateTime.of(2026, 12, 26, 9, 0, 0, 0, ZoneId.of("Europe/London"));

    private Schedules() {
    }

    /** a5, restarted every so many seconds. */
    static RestartSchedule every(long seconds) {
        return new Gson().fromJson("{\"id\":\"a5\",\"every_hours\":" + seconds / 3600.0 + "}", RestartSchedule.class);
    }

    /** a5, restarted at these times of day. */
    static RestartSchedule at(String... times) {
        return new Gson().fromJson("{\"id\":\"a5\",\"at\":[\"" + String.join("\",\"", times) + "\"]}",
                RestartSchedule.class);
    }
}
