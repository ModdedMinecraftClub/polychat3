package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;

/** Which entries validate() lets through, read from JSON as leniently as the hub reads the real file. */
class RestartScheduleTest {
    // Lenient, as ConfigLoader is: that is what lets NaN and Infinity into a config file
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.LENIENT).create();

    private static RestartSchedule schedule(String json) {
        return GSON.fromJson(json, RestartSchedule.class);
    }

    /** The message of the exception validate() throws for this entry. */
    private static String refusal(String json) {
        RestartSchedule schedule = schedule(json);
        return assertThrows(IllegalArgumentException.class, schedule::validate).getMessage();
    }

    @Test
    void anEntryWithAnIdAndHoursPasses() {
        RestartSchedule schedule = schedule("{\"id\":\"a5\",\"every_hours\":6}");
        assertDoesNotThrow(schedule::validate);
        assertEquals("a5", schedule.getId());
        assertEquals(6.0, schedule.getEveryHours());
    }

    @Test
    void hoursMayHaveAFraction() {
        RestartSchedule schedule = schedule("{\"id\":\"a5\",\"every_hours\":0.5}");
        assertDoesNotThrow(schedule::validate);
        assertEquals(0.5, schedule.getEveryHours());
    }

    @Test
    void theLongestTimeIsThirtyDays() {
        assertDoesNotThrow(schedule("{\"id\":\"a5\",\"every_hours\":720}")::validate);
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":720.5}").contains("every_hours for a5"));
    }

    @Test
    void aMissingOrInvalidIdIsRefused() {
        assertTrue(refusal("{\"every_hours\":6}").contains("needs an id"));
        assertTrue(refusal("{\"id\":\"\",\"every_hours\":6}").contains("needs an id"));
        assertTrue(refusal("{\"id\":\"All The Mods\",\"every_hours\":6}").contains("needs an id"));
    }

    @Test
    void missingHoursAreRefused() {
        // A missing key is 0, which would restart the server the moment it has started
        assertTrue(refusal("{\"id\":\"a5\"}").contains("every_hours for a5"));
    }

    @Test
    void zeroOrFewerHoursAreRefused() {
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":0}").contains("every_hours for a5"));
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":-6}").contains("every_hours for a5"));
    }

    @Test
    void lessThanAMinuteIsRefused() {
        // 0.0001 hours rounds to 0 seconds, which would stop the server the moment it has started
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":0.0001}").contains("every_hours for a5"));
        // 57.6 seconds
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":0.016}").contains("every_hours for a5"));
    }

    @Test
    void theShortestTimeIsOneMinute() {
        // 61.2 seconds
        assertDoesNotThrow(schedule("{\"id\":\"a5\",\"every_hours\":0.017}")::validate);
        assertEquals(60, Math.round(RestartSchedule.MIN_HOURS * 3600));
    }

    @Test
    void hoursThatAreNotANumberAreRefused() {
        // Every comparison with NaN is false, so a test written as "too small or too large" lets it through
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":NaN}").contains("every_hours for a5"));
    }

    @Test
    void endlessHoursAreRefused() {
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":Infinity}").contains("every_hours for a5"));
        // Too large for a double, so Gson reads it as Infinity
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":1e999}").contains("every_hours for a5"));
    }

    @Test
    void timesOfDayReplaceTheHours() {
        RestartSchedule schedule = schedule("{\"id\":\"gtnh\",\"at\":[\"02:00\",\"18:30\"]}");
        assertDoesNotThrow(schedule::validate);
        assertTrue(schedule.hasTimes());
        assertEquals(Arrays.asList(LocalTime.of(2, 0), LocalTime.of(18, 30)), schedule.getTimes());
    }

    @Test
    void hoursAndTimesTogetherAreRefused() {
        assertTrue(refusal("{\"id\":\"a5\",\"every_hours\":4,\"at\":[\"02:00\"]}").contains("a5 has both"));
    }

    @Test
    void aTextThatIsNotATimeIsRefused() {
        for (String text : Arrays.asList("2am", "2:00", "25:00", "24:00", "")) {
            String message = refusal("{\"id\":\"a5\",\"at\":[\"02:00\",\"" + text + "\"]}");
            assertEquals("at for a5 must hold times such as 02:00, has " + text, message);
        }
    }

    @Test
    void aMissingTimeIsRefused() {
        // A comma too many reads as null
        assertTrue(refusal("{\"id\":\"a5\",\"at\":[\"02:00\",]}").contains("at for a5"));
    }

    @Test
    void noTimesAtAllIsTheSameAsNoKey() {
        assertTrue(refusal("{\"id\":\"a5\",\"at\":[]}").contains("every_hours for a5"));
    }
}
