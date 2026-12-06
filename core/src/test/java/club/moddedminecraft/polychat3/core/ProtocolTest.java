package club.moddedminecraft.polychat3.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** What counts as a player name and as a reason, and above all what doesn't: both end up in a game's console. */
class ProtocolTest {
    private static boolean name(String text) {
        return Protocol.PLAYER_NAME.matcher(text).matches();
    }

    private static boolean reason(String text) {
        return Protocol.REASON.matcher(text).matches();
    }

    private static String repeat(char character, int times) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < times; i++) {
            text.append(character);
        }
        return text.toString();
    }

    @Test
    void aPlayerNameIsLettersDigitsAndUnderscores() {
        assertTrue(name("Steve"));
        assertTrue(name("alex_99"));
        assertTrue(name("X"));
        assertTrue(name("_"));
        assertTrue(name(repeat('a', 16)));
    }

    @Test
    void aPlayerNameIsNeverEmptyOrLongerThan16() {
        assertFalse(name(""));
        assertFalse(name(repeat('a', 17)));
    }

    @Test
    void aSelectorIsNoPlayerName() {
        assertFalse(name("@a"));
        assertFalse(name("@e[type=player]"));
        assertFalse(name("Steve@"));
    }

    @Test
    void aPlayerNameHoldsNothingAConsoleCouldReadAsMore() {
        assertFalse(name("Steve Alex"));
        assertFalse(name(" Steve"));
        assertFalse(name("Steve\n"));
        assertFalse(name("Steve-1"));
        assertFalse(name("ec561538-f3fd-461d-aff5-086b22154bce"));
        assertFalse(name("Stève"));
    }

    @Test
    void aReasonIsOneLineOfText() {
        assertTrue(reason("griefing spawn"));
        assertTrue(reason("x"));
        assertTrue(reason("3rd warning: spam, see #staff"));
        assertTrue(reason(repeat('a', 200)));
    }

    @Test
    void aReasonIsNeverEmptyBlankOrLongerThan200() {
        assertFalse(reason(""));
        assertFalse(reason(" "));
        assertFalse(reason(" griefing"));
        assertFalse(reason(repeat('a', 201)));
    }

    @Test
    void aReasonHoldsNoLineBreak() {
        assertFalse(reason("griefing\nop Steve"));
        assertFalse(reason("griefing\r"));
        assertFalse(reason("\ngriefing"));
    }

    @Test
    void aReasonHoldsNoSelector() {
        assertFalse(reason("@e"));
        assertFalse(reason("griefing with @a"));
        assertFalse(reason("mail admin@example.com"));
    }
}
