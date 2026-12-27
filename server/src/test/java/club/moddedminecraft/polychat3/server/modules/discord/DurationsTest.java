package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class DurationsTest {
    @Test
    void everyUnitIsRead() {
        assertEquals(60, Durations.seconds("1m"));
        assertEquals(3600, Durations.seconds("1h"));
        assertEquals(86400, Durations.seconds("1d"));
        assertEquals(604800, Durations.seconds("1w"));
    }

    @Test
    void theWholeNumberCounts() {
        assertEquals(30 * 60, Durations.seconds("30m"));
        assertEquals(365 * 86400, Durations.seconds("365d"));
        // More than an int holds
        assertEquals(9999L * 604800, Durations.seconds("9999w"));
    }

    @Test
    void capitalsAndSpacesAroundItDontMatter() {
        assertEquals(7 * 86400, Durations.seconds(" 7D "));
    }

    @Test
    void anythingElseIsNotADuration() {
        for (String typed : new String[] {"", "7", "d", "0d", "07d", "-7d", "1.5h", "7 d", "7dd", "7s", "7y", "10000d",
                "forever"}) {
            assertNull(Durations.seconds(typed), typed);
        }
    }
}
