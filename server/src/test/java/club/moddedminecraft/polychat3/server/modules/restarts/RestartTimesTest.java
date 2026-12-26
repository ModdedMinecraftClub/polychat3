package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/** How long it is until the next of a server's times of day. The date and time are passed in, so nothing waits. */
class RestartTimesTest {
    private static final long HOUR = 3600;
    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    private static RestartTimes times(String... texts) {
        List<LocalTime> times = new ArrayList<>();
        for (String text : texts) {
            times.add(LocalTime.parse(text));
        }
        return new RestartTimes(times);
    }

    /** A moment on 26 December 2026 in London. */
    private static ZonedDateTime at(String time) {
        return ZonedDateTime.of(2026, 12, 26, 0, 0, 0, 0, LONDON).with(LocalTime.parse(time));
    }

    @Test
    void theNearestTimeLaterTodayIsNext() {
        RestartTimes gtnh = times("02:00", "06:00", "10:00", "14:00", "18:00", "22:00");
        assertEquals(HOUR, gtnh.secondsUntilNext(at("09:00"), 300));
    }

    @Test
    void theOrderOfTheTimesDoesNotMatter() {
        assertEquals(HOUR, times("22:00", "10:00", "14:00").secondsUntilNext(at("09:00"), 300));
    }

    @Test
    void afterTheLastTimeOfTheDayTheFirstOneTomorrowIsNext() {
        RestartTimes gtnh = times("02:00", "06:00", "10:00", "14:00", "18:00", "22:00");
        assertEquals(3 * HOUR + 1800, gtnh.secondsUntilNext(at("22:30"), 300));
    }

    @Test
    void midnightIsTomorrow() {
        assertEquals(HOUR, times("00:00", "12:00").secondsUntilNext(at("23:00"), 300));
    }

    @Test
    void oneTimeADayThatHasPassedIsTomorrow() {
        assertEquals(23 * HOUR, times("05:00").secondsUntilNext(at("06:00"), 300));
    }

    @Test
    void aTimeTooCloseIsLeftForTheNextOne() {
        // Started at 09:58, two minutes before a restart, with a longest warning of five minutes
        assertEquals(4 * HOUR + 120, times("10:00", "14:00").secondsUntilNext(at("09:58"), 300));
    }

    @Test
    void aTimeExactlyFarEnoughAwayCounts() {
        assertEquals(300, times("10:00", "14:00").secondsUntilNext(at("09:55"), 300));
    }

    @Test
    void theNightTheClocksGoForwardIsAnHourShorter() {
        // On 29 March 2026 London goes from 01:00 straight to 02:00
        ZonedDateTime evening = ZonedDateTime.of(2026, 3, 28, 22, 0, 0, 0, LONDON);
        assertEquals(5 * HOUR, times("04:00").secondsUntilNext(evening, 300));
    }
}
