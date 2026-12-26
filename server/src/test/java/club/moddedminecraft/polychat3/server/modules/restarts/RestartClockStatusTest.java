package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.ServerState;

/** What each state does to a server's clock, seen through secondsLeft. Time is passed in, so nothing waits. */
class RestartClockStatusTest {
    private static final long HOUR = 3600;

    /** A clock for a restart every hour, with warnings 5 minutes, 1 minute and 10 seconds before. */
    private static RestartClock clock() {
        return new RestartClock(Schedules.every(HOUR), Arrays.asList(60, 300, 10));
    }

    @Test
    void aNewClockHasNoRestartDue() {
        assertEquals(0, clock().secondsLeft(1000));
    }

    @Test
    void startedStartsAClockAWholePeriodLong() {
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, 1000, Schedules.NINE);
        assertEquals(HOUR, clock.secondsLeft(1000));
        assertEquals(HOUR - 600, clock.secondsLeft(1600));
    }

    @Test
    void theClockWorksFromANegativeTime() {
        // System.nanoTime() may be negative, so the hub's seconds may be too
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, -5000, Schedules.NINE);
        assertEquals(HOUR - 100, clock.secondsLeft(-4900));
    }

    @Test
    void aSecondStartedDoesNotStartTheClockAgain() {
        // The hub relays a server's state on every handshake, so started can arrive twice
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, 1000, Schedules.NINE);
        clock.status(ServerState.STARTED, 1600, Schedules.NINE);
        assertEquals(HOUR - 600, clock.secondsLeft(1600));
    }

    @Test
    void offlineAndUnresponsiveKeepTheClock() {
        // A network drop is not a restart
        for (ServerState down : Arrays.asList(ServerState.OFFLINE, ServerState.UNRESPONSIVE)) {
            RestartClock clock = clock();
            clock.status(ServerState.STARTED, 1000, Schedules.NINE);
            clock.status(down, 1100, Schedules.NINE);
            assertEquals(HOUR - 100, clock.secondsLeft(1100), down.toString());
            clock.status(ServerState.STARTED, 1600, Schedules.NINE);
            assertEquals(HOUR - 600, clock.secondsLeft(1600), down.toString());
        }
    }

    @Test
    void everyOtherStateEndsTheClock() {
        for (ServerState stopped : Arrays.asList(ServerState.STARTING, ServerState.STOPPING, ServerState.STOPPED,
                ServerState.CRASHED)) {
            RestartClock clock = clock();
            clock.status(ServerState.STARTED, 1000, Schedules.NINE);
            clock.status(stopped, 1100, Schedules.NINE);
            assertEquals(0, clock.secondsLeft(1100), stopped.toString());
            // The next started is a new run of the server, so it gets a whole period
            clock.status(ServerState.STARTED, 1600, Schedules.NINE);
            assertEquals(HOUR, clock.secondsLeft(1600), stopped.toString());
        }
    }

    @Test
    void aServerBackWithLittleTimeLeftGetsItsLongestWarning() {
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        clock.status(ServerState.OFFLINE, 100, Schedules.NINE);
        // 20 seconds before the restart was due
        clock.status(ServerState.STARTED, HOUR - 20, Schedules.NINE);
        assertEquals(300, clock.secondsLeft(HOUR - 20));
    }

    @Test
    void aServerBackAfterItsRestartWasDueGetsItsLongestWarning() {
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        clock.status(ServerState.UNRESPONSIVE, 100, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR + 5000, Schedules.NINE);
        assertEquals(300, clock.secondsLeft(HOUR + 5000));
    }

    @Test
    void aServerThatCameBackIsUpAgain() {
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        clock.status(ServerState.OFFLINE, 100, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR - 20, Schedules.NINE);
        // It is up now, so another started 120 seconds later must not give it the longest warning again
        clock.status(ServerState.STARTED, HOUR + 100, Schedules.NINE);
        assertEquals(180, clock.secondsLeft(HOUR + 100));
    }

    @Test
    void aServerBackWithoutWarningsKeepsItsClock() {
        RestartClock clock = new RestartClock(Schedules.every(HOUR), Collections.emptyList());
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        clock.status(ServerState.OFFLINE, 100, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR - 20, Schedules.NINE);
        assertEquals(20, clock.secondsLeft(HOUR - 20));
    }

    @Test
    void startedWhileUpNeverMovesTheRestart() {
        // Only a server that was away gets the longest warning again
        RestartClock clock = clock();
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        clock.status(ServerState.STARTED, HOUR - 20, Schedules.NINE);
        assertEquals(20, clock.secondsLeft(HOUR - 20));
    }

    @Test
    void aServerWithTimesOfDayRunsUntilTheNextOne() {
        // The clock is told it is nine in the morning
        RestartClock clock = new RestartClock(Schedules.at("06:00", "10:00", "14:00"), Arrays.asList(300, 60));
        clock.status(ServerState.STARTED, 1000, Schedules.NINE);
        assertEquals(HOUR, clock.secondsLeft(1000));
    }

    @Test
    void aServerStartedJustBeforeATimeOfDayRunsUntilTheOneAfter() {
        // Two minutes is less than the longest warning
        RestartClock clock = new RestartClock(Schedules.at("10:00", "14:00"), Arrays.asList(300, 60));
        clock.status(ServerState.STARTED, 1000, Schedules.NINE.plusMinutes(58));
        assertEquals(4 * HOUR + 120, clock.secondsLeft(1000));
    }

    @Test
    void aRestartAtATimeOfDayIsFollowedByTheNextTime() {
        RestartClock clock = new RestartClock(Schedules.at("10:00", "14:00"), Collections.emptyList());
        clock.status(ServerState.STARTED, 0, Schedules.NINE);
        assertEquals(RestartClock.Action.STOP, clock.tick(HOUR));
        clock.status(ServerState.STOPPED, HOUR + 20, Schedules.NINE.plusSeconds(HOUR + 20));
        // Five minutes to start again, which must not move the next restart
        clock.status(ServerState.STARTED, HOUR + 300, Schedules.NINE.plusSeconds(HOUR + 300));
        assertEquals(4 * HOUR - 300, clock.secondsLeft(HOUR + 300));
    }
}
