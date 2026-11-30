package club.moddedminecraft.polychat3.server.modules.restarts;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;

/** Which config files validate() lets through, read from JSON as leniently as the hub reads the real file. */
class RestartsConfigTest {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.LENIENT).create();

    private static RestartsConfig config(String json) {
        return GSON.fromJson(json, RestartsConfig.class);
    }

    /** The message of the exception validate() throws for this config. */
    private static String refusal(String json) {
        RestartsConfig config = config(json);
        return assertThrows(IllegalArgumentException.class, config::validate).getMessage();
    }

    @Test
    void aConfigWithWarningsAndServersPasses() {
        RestartsConfig config = config("{\"warnings_s\":[120,5],\"servers\":[{\"id\":\"a5\",\"every_hours\":6},"
                + "{\"id\":\"t17\",\"every_hours\":0.5}]}");
        assertDoesNotThrow(config::validate);
        assertEquals(Arrays.asList(120, 5), config.getWarningSeconds());
        assertEquals(2, config.getServers().size());
        assertEquals("t17", config.getServers().get(1).getId());
        assertEquals(0.5, config.getServers().get(1).getEveryHours());
    }

    @Test
    void anEmptyConfigPassesAndRestartsNothing() {
        RestartsConfig config = config("{}");
        assertDoesNotThrow(config::validate);
        assertTrue(config.getServers().isEmpty());
        assertEquals(Arrays.asList(300, 60, 30, 10), config.getWarningSeconds());
    }

    @Test
    void theDefaultFilePassesAndRestartsNothing() throws IOException {
        // A default that named a server would stop a real one on the first start with the module switched on
        RestartsConfig config;
        try (InputStream in = RestartsConfigTest.class.getResourceAsStream("/defaults/restarts.jsonc")) {
            assertNotNull(in, "defaults/restarts.jsonc is missing from the jar");
            Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8);
            config = GSON.fromJson(reader, RestartsConfig.class);
        }
        assertDoesNotThrow(config::validate);
        assertTrue(config.getServers().isEmpty());
        assertEquals(Arrays.asList(300, 60, 30, 10), config.getWarningSeconds());
    }

    @Test
    void noWarningsAtAllPasses() {
        RestartsConfig config = config("{\"warnings_s\":[]}");
        assertDoesNotThrow(config::validate);
        assertTrue(config.getWarningSeconds().isEmpty());
    }

    @Test
    void keysSetToNullAreEmptyLists() {
        RestartsConfig config = config("{\"warnings_s\":null,\"servers\":null}");
        assertDoesNotThrow(config::validate);
        assertTrue(config.getWarningSeconds().isEmpty());
        assertTrue(config.getServers().isEmpty());
    }

    @Test
    void aNullWarningIsRefused() {
        assertTrue(refusal("{\"warnings_s\":[60,null]}").contains("warnings_s must hold whole seconds"));
    }

    @Test
    void aWarningBelowOneSecondIsRefused() {
        assertTrue(refusal("{\"warnings_s\":[60,0]}").contains("has 0"));
        assertTrue(refusal("{\"warnings_s\":[-30,60]}").contains("has -30"));
    }

    @Test
    void aNullServerIsRefused() {
        assertTrue(refusal("{\"servers\":[{\"id\":\"a5\",\"every_hours\":6},null]}")
                .contains("servers must hold servers"));
    }

    @Test
    void anInvalidServerIsRefused() {
        assertTrue(refusal("{\"servers\":[{\"id\":\"a5\"}]}").contains("every_hours for a5"));
        assertTrue(refusal("{\"servers\":[{\"every_hours\":6}]}").contains("needs an id"));
    }

    @Test
    void aServerListedTwiceIsRefused() {
        // Two entries for one server would run two countdowns against each other
        assertTrue(refusal("{\"servers\":[{\"id\":\"a5\",\"every_hours\":6},{\"id\":\"t17\",\"every_hours\":6},"
                + "{\"id\":\"a5\",\"every_hours\":12}]}").contains("servers lists a5 twice"));
    }
}
