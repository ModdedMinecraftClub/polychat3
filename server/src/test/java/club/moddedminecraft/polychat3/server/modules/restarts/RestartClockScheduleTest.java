package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.ServerState;

/** When a reload may keep a clock: only when the new schedule is the one it was made from. */
class RestartClockScheduleTest {
    private final RestartClock clock = new RestartClock(Schedules.every(3600), Arrays.asList(300, 60, 10));

    @Test
    void theSamePeriodAndWarningsAreTheSameSchedule() {
        assertTrue(clock.sameSchedule(Schedules.every(3600), Arrays.asList(300, 60, 10)));
    }

    /** The clock sorts its warnings, so the order in the file must not count as a change. */
    @Test
    void theOrderOfTheWarningsDoesNotMatter() {
        assertTrue(clock.sameSchedule(Schedules.every(3600), Arrays.asList(10, 300, 60)));
    }

    @Test
    void anotherPeriodIsAnotherSchedule() {
        assertFalse(clock.sameSchedule(Schedules.every(7200), Arrays.asList(300, 60, 10)));
    }

    @Test
    void otherWarningsAreAnotherSchedule() {
        assertFalse(clock.sameSchedule(Schedules.every(3600), Arrays.asList(300, 60)));
        assertFalse(clock.sameSchedule(Schedules.every(3600), Arrays.asList(300, 60, 30)));
        assertFalse(clock.sameSchedule(Schedules.every(3600), Collections.emptyList()));
    }

    /** What the clock has counted so far is no part of its schedule. */
    @Test
    void aClockThatIsRunningStillHasItsSchedule() {
        clock.status(ServerState.STARTED, 1000, Schedules.NINE);
        clock.tick(4400);
        assertTrue(clock.sameSchedule(Schedules.every(3600), Arrays.asList(300, 60, 10)));
    }

    @Test
    void aClockWithoutWarningsMatchesNoWarnings() {
        RestartClock silent = new RestartClock(Schedules.every(3600), Collections.emptyList());
        assertTrue(silent.sameSchedule(Schedules.every(3600), Collections.emptyList()));
        assertFalse(silent.sameSchedule(Schedules.every(3600), Arrays.asList(10)));
    }

    @Test
    void timesOfDayAreComparedWithTimesOfDay() {
        RestartClock timed = new RestartClock(Schedules.at("02:00", "06:00"), Arrays.asList(300));
        assertTrue(timed.sameSchedule(Schedules.at("02:00", "06:00"), Arrays.asList(300)));
        assertFalse(timed.sameSchedule(Schedules.at("02:00", "07:00"), Arrays.asList(300)));
        assertFalse(timed.sameSchedule(Schedules.every(3600), Arrays.asList(300)));
        assertFalse(clock.sameSchedule(Schedules.at("02:00"), Arrays.asList(300, 60, 10)));
    }
}
