package club.moddedminecraft.polychat3.server.modules.discord.applications;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** One entry of the applications' server list, read from JSON the way the hub reads the real file. */
class ApplicationServerTest {
    private static final String ROLE = "123456789012345678";

    private static ApplicationServer server(String json) {
        return new Gson().fromJson(json, ApplicationServer.class);
    }

    /** An entry with these three values; null leaves the key out. */
    private static ApplicationServer server(String id, String name, String roleId) {
        StringBuilder json = new StringBuilder("{");
        add(json, "id", id);
        add(json, "name", name);
        add(json, "role_id", roleId);
        return server(json.append("}").toString());
    }

    private static void add(StringBuilder json, String key, String value) {
        if (value == null) {
            return;
        }
        if (json.length() > 1) {
            json.append(",");
        }
        json.append(new Gson().toJson(key)).append(":").append(new Gson().toJson(value));
    }

    private static String letters(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append('a');
        }
        return text.toString();
    }

    @Test
    void everyKeyIsRead() {
        ApplicationServer server = server("{\"id\":\"a5\",\"name\":\"All the Mods 5\",\"role_id\":\"" + ROLE + "\"}");
        assertDoesNotThrow(server::validate);
        assertEquals("a5", server.getId());
        assertEquals("All the Mods 5", server.getName());
        assertEquals(ROLE, server.getRoleId());
    }

    @Test
    void anEntryWithoutAnIdIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                server(null, "All the Mods 5", ROLE)::validate);
        assertEquals("applications.servers needs an id of 1 to 16 lowercase letters, digits, _ or -, has null",
                refused.getMessage());
    }

    @Test
    void anIdTheHubWouldRefuseIsRefused() {
        assertThrows(IllegalArgumentException.class, server("", "All the Mods 5", ROLE)::validate);
        assertThrows(IllegalArgumentException.class, server("A5", "All the Mods 5", ROLE)::validate);
        assertThrows(IllegalArgumentException.class, server("all the mods", "All the Mods 5", ROLE)::validate);
        assertThrows(IllegalArgumentException.class, server("seventeen-letters", "All the Mods 5", ROLE)::validate);
    }

    @Test
    void anEntryWithoutANameIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                server("a5", null, ROLE)::validate);
        assertEquals("applications.servers needs a name that is not null, not blank, and at most 100 characters, "
                + "has null", refused.getMessage());
    }

    @Test
    void aBlankNameIsRefused() {
        assertThrows(IllegalArgumentException.class, server("a5", "", ROLE)::validate);
        assertThrows(IllegalArgumentException.class, server("a5", "   ", ROLE)::validate);
    }

    @Test
    void aNameIsAtMostAHundredCharacters() {
        assertDoesNotThrow(server("a5", letters(ApplicationServer.MAX_NAME), ROLE)::validate);
        assertThrows(IllegalArgumentException.class,
                server("a5", letters(ApplicationServer.MAX_NAME + 1), ROLE)::validate);
    }

    @Test
    void anEntryWithoutARoleIdIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                server("a5", "All the Mods 5", null)::validate);
        assertEquals("applications.servers needs a role_id that is not null and only digits, has null",
                refused.getMessage());
    }

    @Test
    void aRoleIdThatIsNotANumberIsRefused() {
        assertThrows(IllegalArgumentException.class, server("a5", "All the Mods 5", "")::validate);
        assertThrows(IllegalArgumentException.class, server("a5", "All the Mods 5", "members")::validate);
        assertThrows(IllegalArgumentException.class, server("a5", "All the Mods 5", "@everyone")::validate);
        assertThrows(IllegalArgumentException.class, server("a5", "All the Mods 5", "123 456")::validate);
    }
}
