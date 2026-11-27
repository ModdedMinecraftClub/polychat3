package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** One entry of info_servers, read from JSON the way the hub reads the real file. */
class InfoServerTest {
    private static InfoServer server(String json) {
        return new Gson().fromJson(json, InfoServer.class);
    }

    @Test
    void everyKeyIsRead() {
        InfoServer server = server("{\"id\":\"a5\",\"name\":\"All the Mods 5\",\"address\":\"a5.example.com\","
                + "\"minecraft\":\"1.15.2\",\"pack_version\":\"1.56\",\"note\":\"Resets every three months\"}");
        assertDoesNotThrow(server::validate);
        assertEquals("a5", server.getId());
        assertEquals("All the Mods 5", server.getName());
        assertEquals("a5.example.com", server.getAddress());
        assertEquals("1.15.2", server.getMinecraft());
        assertEquals("1.56", server.getPackVersion());
        assertEquals("Resets every three months", server.getNote());
    }

    @Test
    void onlyTheIdIsNeededAndTheRestIsEmpty() {
        InfoServer server = server("{\"id\":\"gtnh\"}");
        assertDoesNotThrow(server::validate);
        assertEquals("", server.getName());
        assertEquals("", server.getAddress());
        assertEquals("", server.getMinecraft());
        assertEquals("", server.getPackVersion());
        assertEquals("", server.getNote());
    }

    @Test
    void anEntryWithoutAnIdIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                server("{\"name\":\"All the Mods 5\"}")::validate);
        assertEquals("info_servers needs an id of 1 to 16 lowercase letters, digits, _ or -, has null",
                refused.getMessage());
    }

    @Test
    void anIdTheHubWouldRefuseIsRefused() {
        assertThrows(IllegalArgumentException.class, server("{\"id\":\"\"}")::validate);
        assertThrows(IllegalArgumentException.class, server("{\"id\":\"A5\"}")::validate);
        assertThrows(IllegalArgumentException.class, server("{\"id\":\"all the mods\"}")::validate);
        assertThrows(IllegalArgumentException.class, server("{\"id\":\"seventeen-letters\"}")::validate);
    }

    @Test
    void everyKindOfLegalIdPasses() {
        assertDoesNotThrow(server("{\"id\":\"a\"}")::validate);
        assertDoesNotThrow(server("{\"id\":\"e2e_test-1\"}")::validate);
        assertDoesNotThrow(server("{\"id\":\"sixteen-letters1\"}")::validate);
    }
}
