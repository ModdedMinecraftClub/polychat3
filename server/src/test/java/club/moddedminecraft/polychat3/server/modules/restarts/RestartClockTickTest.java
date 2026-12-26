package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.server.modules.restarts.RestartClock.Action;

/** When tick warns and when it stops. Time is passed in, so nothing waits. */
class RestartClockTickTest {
    private static final long HOUR = 3600;

    /** A clock for a restart every hour, warnings 5 minutes, 1 minute and 10 seconds before, started at 0. */
    private static RestartClock started() {
        RestartClock clock = new RestartClock(Schedules.every(HOUR), Arrays.asList(60, 300, 10));
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        return clock;
    }

    @Test
    void nothingIsDueForAServerThatNeverStarted() {
        RestartClock clock = new RestartClock(Schedules.every(HOUR), Arrays.asList(60, 300, 10));
        assertEquals(Action.NOTHING, clock.tick(0));
        assertEquals(Action.NOTHING, clock.tick(HOUR * 2));
    }

    @Test
    void nothingIsDueBeforeTheFirstWarning() {
        RestartClock clock = started();
        assertEquals(Action.NOTHING, clock.tick(0));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 301));
    }

    @Test
    void eachWarningIsGivenOnceThenTheServerIsStopped() {
        RestartClock clock = started();
        assertEquals(Action.WARN, clock.tick(HOUR - 300));
        assertEquals(300, clock.secondsLeft(HOUR - 300));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 299));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 61));
        assertEquals(Action.WARN, clock.tick(HOUR - 60));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 59));
        assertEquals(Action.WARN, clock.tick(HOUR - 10));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 9));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 1));
        assertEquals(Action.STOP, clock.tick(HOUR));
    }

    @Test
    void aWarningIsGivenWhenItsTimeHasPassedNotOnlyAtTheExactSecond() {
        // The hub thread may be busy for a moment, so a tick can come late
        RestartClock clock = started();
        assertEquals(Action.NOTHING, clock.tick(HOUR - 302));
        assertEquals(Action.WARN, clock.tick(HOUR - 297));
        assertEquals(297, clock.secondsLeft(HOUR - 297));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 296));
    }

    @Test
    void severalWarningsDueAtOnceAreOneWarning() {
        RestartClock clock = started();
        assertEquals(Action.WARN, clock.tick(HOUR - 5));
        assertEquals(Action.NOTHING, clock.tick(HOUR - 4));
        assertEquals(Action.STOP, clock.tick(HOUR));
    }

    @Test
    void theServerIsStoppedOnce() {
        RestartClock clock = started();
        assertEquals(Action.STOP, clock.tick(HOUR));
        assertEquals(Action.NOTHING, clock.tick(HOUR + 1));
        assertEquals(Action.NOTHING, clock.tick(HOUR * 3));
        assertEquals(0, clock.secondsLeft(HOUR + 1));
    }

    @Test
    void anOverdueRestartIsAStopNotAWarning() {
        RestartClock clock = started();
        assertEquals(Action.STOP, clock.tick(HOUR + 50));
    }

    @Test
    void nothingIsDueWhileTheServerIsAway() {
        // It can't be told and can't be stopped; status gives it a countdown when it is back
        for (ServerState away : Arrays.asList(ServerState.OFFLINE, ServerState.UNRESPONSIVE)) {
            RestartClock clock = started();
            clock.status(away, 100, Schedules.NINE);
            assertEquals(Action.NOTHING, clock.tick(HOUR - 300), away.toString());
            assertEquals(Action.NOTHING, clock.tick(HOUR + 10), away.toString());
        }
    }

    @Test
    void aServerBackAfterItsRestartWasDueGetsAWholeCountdown() {
        RestartClock clock = started();
        clock.status(ServerState.OFFLINE, 100, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR + 20, Schedules.NINE);
        assertEquals(Action.WARN, clock.tick(HOUR + 20));
        assertEquals(300, clock.secondsLeft(HOUR + 20));
        assertEquals(Action.NOTHING, clock.tick(HOUR + 21));
        assertEquals(Action.WARN, clock.tick(HOUR + 260));
        assertEquals(Action.WARN, clock.tick(HOUR + 310));
        assertEquals(Action.STOP, clock.tick(HOUR + 320));
    }

    @Test
    void aServerThatWasWarnedAndWentAwayIsWarnedFromTheStartAgain() {
        RestartClock clock = started();
        assertEquals(Action.WARN, clock.tick(HOUR - 300));
        assertEquals(Action.WARN, clock.tick(HOUR - 60));
        clock.status(ServerState.UNRESPONSIVE, HOUR - 50, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR - 40, Schedules.NINE);
        assertEquals(Action.WARN, clock.tick(HOUR - 40));
        assertEquals(300, clock.secondsLeft(HOUR - 40));
    }

    @Test
    void nothingIsDueOnceTheServerIsStopping() {
        // Someone stopped it by hand before its time
        RestartClock clock = started();
        clock.status(ServerState.STOPPING, HOUR - 100, Schedules.NINE);
        assertEquals(Action.NOTHING, clock.tick(HOUR - 60));
        assertEquals(Action.NOTHING, clock.tick(HOUR));
    }

    @Test
    void theNextRunOfTheServerIsWarnedAndStoppedAgain() {
        RestartClock clock = started();
        assertEquals(Action.WARN, clock.tick(HOUR - 5));
        assertEquals(Action.STOP, clock.tick(HOUR));
        clock.status(ServerState.STOPPING, HOUR + 1, Schedules.NINE);
        clock.status(ServerState.STOPPED, HOUR + 5, Schedules.NINE);
        clock.status(ServerState.STARTING, HOUR + 60, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR + 200, Schedules.NINE);
        assertEquals(Action.NOTHING, clock.tick(HOUR + 201));
        assertEquals(Action.WARN, clock.tick(HOUR + 200 + HOUR - 300));
        assertEquals(Action.WARN, clock.tick(HOUR + 200 + HOUR - 60));
        assertEquals(Action.WARN, clock.tick(HOUR + 200 + HOUR - 10));
        assertEquals(Action.STOP, clock.tick(HOUR + 200 + HOUR));
    }

    @Test
    void aClockWithoutWarningsOnlyStops() {
        RestartClock clock = new RestartClock(Schedules.every(HOUR), Collections.emptyList());
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        assertEquals(Action.NOTHING, clock.tick(HOUR - 1));
        assertEquals(Action.STOP, clock.tick(HOUR));
    }

    @Test
    void aPeriodShorterThanTheLongestWarningWarnsAtOnce() {
        RestartClock clock = new RestartClock(Schedules.every(180), Arrays.asList(300, 60, 10));
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        assertEquals(Action.WARN, clock.tick(0));
        assertEquals(180, clock.secondsLeft(0));
        assertEquals(Action.NOTHING, clock.tick(1));
        assertEquals(Action.WARN, clock.tick(120));
        assertEquals(Action.WARN, clock.tick(170));
        assertEquals(Action.STOP, clock.tick(180));
    }
}
