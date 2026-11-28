package club.moddedminecraft.polychat3.server.config;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** Which config files validate() lets through, read from JSON the way the hub reads the real file. */
class ConfigTest {
    private static Config config(String json) {
        return new Gson().fromJson(json, Config.class);
    }

    /** The message of the exception validate() throws for this config. */
    private static String refusal(String json) {
        Config config = config(json);
        return assertThrows(IllegalArgumentException.class, config::validate).getMessage();
    }

    @Test
    void aFullConfigPasses() {
        Config config = config("{\"server_token\":\"secret\",\"bind_address\":\"10.0.0.5\",\"server_port\":5005,"
                + "\"modules\":[\"broadcasts\",\"console\"],\"command_timeout_s\":20}");
        assertDoesNotThrow(config::validate);
        assertEquals("secret", config.getToken());
        assertEquals("10.0.0.5", config.getBindAddress());
        assertEquals(5005, config.getPort());
        assertEquals(Arrays.asList("broadcasts", "console"), config.getModules());
        assertEquals(20, config.getCommandTimeoutSeconds());
    }

    @Test
    void missingKeysGetTheirDefaults() {
        Config config = config("{\"server_token\":\"secret\",\"server_port\":5005}");
        assertDoesNotThrow(config::validate);
        assertEquals(Collections.emptyList(), config.getModules());
        assertEquals(10, config.getCommandTimeoutSeconds());
    }

    @Test
    void aMissingBindAddressIsThisMachineOnly() {
        Config config = config("{\"server_token\":\"secret\",\"server_port\":5005}");
        assertDoesNotThrow(config::validate);
        assertEquals("127.0.0.1", config.getBindAddress());
    }

    @Test
    void aBlankBindAddressIsRefused() {
        assertTrue(refusal("{\"server_token\":\"secret\",\"bind_address\":\"  \",\"server_port\":5005}")
                .contains("bind_address"));
    }

    @Test
    void aNullBindAddressIsRefused() {
        assertTrue(refusal("{\"server_token\":\"secret\",\"bind_address\":null,\"server_port\":5005}")
                .contains("bind_address"));
    }

    @Test
    void aMissingOrBlankTokenIsRefused() {
        assertTrue(refusal("{\"server_port\":5005}").contains("server_token"));
        assertTrue(refusal("{\"server_token\":\" \",\"server_port\":5005}").contains("server_token"));
    }

    @Test
    void aPortOutOfRangeIsRefused() {
        assertTrue(refusal("{\"server_token\":\"secret\"}").contains("server_port"));
        assertTrue(refusal("{\"server_token\":\"secret\",\"server_port\":70000}").contains("server_port"));
    }

    @Test
    void aCommandTimeoutBelowOneSecondIsRefused() {
        assertTrue(refusal("{\"server_token\":\"secret\",\"server_port\":5005,\"command_timeout_s\":0}")
                .contains("command_timeout_s"));
    }
}
