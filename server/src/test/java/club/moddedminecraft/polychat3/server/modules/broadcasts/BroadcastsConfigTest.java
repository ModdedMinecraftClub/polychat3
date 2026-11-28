package club.moddedminecraft.polychat3.server.modules.broadcasts;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** Which config files validate() lets through, read from JSON the way the hub reads the real file. */
class BroadcastsConfigTest {
    private static BroadcastsConfig config(String json) {
        return new Gson().fromJson(json, BroadcastsConfig.class);
    }

    /** The message of the exception validate() throws for this config. */
    private static String refusal(String json) {
        BroadcastsConfig config = config(json);
        return assertThrows(IllegalArgumentException.class, config::validate).getMessage();
    }

    @Test
    void aConfigLikeTheDefaultPasses() {
        BroadcastsConfig config = config("{\"interval_minutes\":7,\"messages\":[\"Join our Discord\",\"Vote\"]}");
        assertDoesNotThrow(config::validate);
        assertEquals(7, config.getIntervalMinutes());
        assertEquals(Arrays.asList("Join our Discord", "Vote"), config.getMessages());
    }

    @Test
    void aMissingIntervalIsSevenMinutes() {
        BroadcastsConfig config = config("{\"messages\":[\"Vote\"]}");
        assertDoesNotThrow(config::validate);
        assertEquals(7, config.getIntervalMinutes());
    }

    @Test
    void anIntervalBelowOneMinuteIsRefused() {
        assertTrue(refusal("{\"interval_minutes\":0,\"messages\":[\"Vote\"]}").contains("interval_minutes"));
    }

    @Test
    void noMessagesAtAllIsRefused() {
        assertTrue(refusal("{}").contains("at least one message"));
        assertTrue(refusal("{\"messages\":[]}").contains("at least one message"));
    }

    @Test
    void aNullMessageIsRefused() {
        // It would fail every time its turn came, since a frame can't hold null
        assertTrue(refusal("{\"messages\":[\"Vote\",null]}").contains("must hold text"));
    }

    @Test
    void aBlankMessageIsRefused() {
        // It would send an empty line to every game server
        assertTrue(refusal("{\"messages\":[\"Vote\",\"\"]}").contains("must hold text"));
        assertTrue(refusal("{\"messages\":[\"   \",\"Vote\"]}").contains("must hold text"));
    }
}
