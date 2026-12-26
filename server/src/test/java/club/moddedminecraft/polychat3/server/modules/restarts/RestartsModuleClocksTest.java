package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import club.moddedminecraft.polychat3.core.payloads.ServerState;

/** Which clocks a reload keeps, which it makes new, and that a new one knows whether its server is running. */
class RestartsModuleClocksTest {
    private static final long NOW = 50_000;
    private static final long SIX_HOURS = 6 * 3600;
    private static final long TWELVE_HOURS = 12 * 3600;

    private static RestartsConfig config(String json) {
        return new Gson().fromJson(json, RestartsConfig.class);
    }

    /** A config with these warnings that restarts a5 every so many hours. */
    private static RestartsConfig a5(String warnings, int hours) {
        return config("{\"warnings_s\":" + warnings + ",\"servers\":[{\"id\":\"a5\",\"every_hours\":" + hours
                + "}]}");
    }

    /** The clock a5 has had since it started 1000 seconds ago, made from six hours and these warnings. */
    private static Map<String, RestartClock> running(Integer... warnings) {
        RestartClock clock = new RestartClock(Schedules.every(SIX_HOURS), Arrays.asList(warnings));
        clock.status(ServerState.STARTED, NOW - 1000, Schedules.NINE);
        Map<String, RestartClock> old = new HashMap<>();
        old.put("a5", clock);
        return old;
    }

    private static Map<String, ServerState> state(String server, ServerState state) {
        Map<String, ServerState> states = new HashMap<>();
        states.put(server, state);
        return states;
    }

    @Test
    void anUnchangedScheduleKeepsItsClockAndTheTimeItCounted() {
        Map<String, RestartClock> old = running(300, 60, 10);
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[10, 300, 60]", 6), old,
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertSame(old.get("a5"), clocks.get("a5"));
        assertEquals(SIX_HOURS - 1000, clocks.get("a5").secondsLeft(NOW));
    }

    /** The server is running and won't say so again, so the new clock must count from the reload. */
    @Test
    void aChangedPeriodMakesANewClockThatCountsFromNow() {
        Map<String, RestartClock> old = running(300, 60, 10);
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[300, 60, 10]", 12), old,
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertNotSame(old.get("a5"), clocks.get("a5"));
        assertEquals(TWELVE_HOURS, clocks.get("a5").secondsLeft(NOW));
    }

    @Test
    void changedWarningsMakeANewClock() {
        Map<String, RestartClock> old = running(300, 60, 10);
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[60]", 6), old,
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertNotSame(old.get("a5"), clocks.get("a5"));
        assertEquals(SIX_HOURS, clocks.get("a5").secondsLeft(NOW));
    }

    @Test
    void aServerNewToTheConfigThatIsRunningStartsCounting() {
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[300]", 6), Collections.emptyMap(),
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertEquals(SIX_HOURS, clocks.get("a5").secondsLeft(NOW));
    }

    /** As when the hub starts: the clock waits for the server's first started. */
    @Test
    void aServerNobodyHeardFromGetsAClockThatWaits() {
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[300]", 6), Collections.emptyMap(),
                Collections.emptyMap(), NOW, Schedules.NINE);
        RestartClock clock = clocks.get("a5");
        assertNotNull(clock);
        assertEquals(RestartClock.Action.NOTHING, clock.tick(NOW + SIX_HOURS + 1));
        clock.status(ServerState.STARTED, NOW + 10, Schedules.NINE);
        assertEquals(SIX_HOURS, clock.secondsLeft(NOW + 10));
    }

    @Test
    void aServerThatIsDownGetsAClockThatWaits() {
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[300]", 6), Collections.emptyMap(),
                state("a5", ServerState.STOPPED), NOW, Schedules.NINE);
        assertEquals(RestartClock.Action.NOTHING, clocks.get("a5").tick(NOW + SIX_HOURS + 1));
    }

    @Test
    void aServerTheConfigNoLongerListsLosesItsClock() {
        Map<String, RestartClock> old = running(300);
        old.put("t17", new RestartClock(Schedules.every(SIX_HOURS), Arrays.asList(300)));
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(a5("[300]", 6), old,
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertEquals(new HashSet<>(Arrays.asList("a5")), clocks.keySet());
        assertEquals(2, old.size(), "the clocks in use must be left alone");
    }

    @Test
    void aConfigThatListsNoServerGivesNoClocks() {
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(config("{\"servers\":[]}"), running(300),
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertEquals(Collections.emptyMap(), clocks);
    }

    /** A reload that moves a running server from hours to times of day. */
    @Test
    void aServerMovedToTimesOfDayCountsToTheNextOne() {
        RestartsConfig config = config("{\"warnings_s\":[300],\"servers\":[{\"id\":\"a5\",\"at\":[\"10:00\"]}]}");
        Map<String, RestartClock> clocks = RestartsModule.clocksFor(config, running(300),
                state("a5", ServerState.STARTED), NOW, Schedules.NINE);
        assertEquals(3600, clocks.get("a5").secondsLeft(NOW));
    }
}
