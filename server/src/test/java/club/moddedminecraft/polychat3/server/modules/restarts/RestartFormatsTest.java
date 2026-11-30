package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The warning text for each kind of time left. */
class RestartFormatsTest {
    @Test
    void wholeMinutesAreSaidAsMinutes() {
        assertEquals("This server restarts in 5 minutes", RestartFormats.warning(300));
    }

    @Test
    void oneMinuteHasNoS() {
        assertEquals("This server restarts in 1 minute", RestartFormats.warning(60));
    }

    @Test
    void lessThanAMinuteIsSaidAsSeconds() {
        assertEquals("This server restarts in 30 seconds", RestartFormats.warning(30));
    }

    @Test
    void oneSecondHasNoS() {
        assertEquals("This server restarts in 1 second", RestartFormats.warning(1));
    }

    @Test
    void aTimeBetweenTwoMinutesNamesBoth() {
        // A tick that comes a second late gives 299, not 300
        assertEquals("This server restarts in 4 minutes 59 seconds", RestartFormats.warning(299));
    }

    @Test
    void nothingLeftIsSaidAsOneSecond() {
        assertEquals("This server restarts in 1 second", RestartFormats.warning(0));
        assertEquals("This server restarts in 1 second", RestartFormats.warning(-5));
    }
}
