package club.moddedminecraft.polychat3.server.modules.discord.applications;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;

/** The "applications" object, read from JSON the way the hub reads the real file. */
class ApplicationsConfigTest {
    private static final String APPLY = "111111111111111111";
    private static final String RESULTS = "222222222222222222";
    private static final String STAFF = "333333333333333333";
    private static final String ROLE = "444444444444444444";

    /** An object that passes validate(), for a test to change one thing in. */
    private static JsonObject valid() {
        JsonObject json = new JsonObject();
        json.addProperty("enabled", true);
        json.addProperty("apply_channel_id", APPLY);
        json.addProperty("results_channel_id", RESULTS);
        json.addProperty("staff_channel_id", STAFF);
        json.add("text", lines("Apply here.", "The screenshot must show your name."));
        json.addProperty("promote_command", "lp user $args parent add member");
        json.add("servers", servers(server("a5"), server("gtnh")));
        return json;
    }

    private static JsonObject server(String id) {
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("name", "Server " + id);
        json.addProperty("role_id", ROLE);
        return json;
    }

    private static JsonArray servers(JsonObject... entries) {
        JsonArray json = new JsonArray();
        for (JsonObject entry : entries) {
            json.add(entry);
        }
        return json;
    }

    /** This many servers with the ids s0, s1 and so on. */
    private static JsonArray servers(int count) {
        JsonArray json = new JsonArray();
        for (int i = 0; i < count; i++) {
            json.add(server("s" + i));
        }
        return json;
    }

    private static JsonArray lines(String... lines) {
        JsonArray json = new JsonArray();
        for (String line : lines) {
            json.add(line);
        }
        return json;
    }

    private static String letters(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append('a');
        }
        return text.toString();
    }

    private static ApplicationsConfig config(JsonObject json) {
        return new Gson().fromJson(json, ApplicationsConfig.class);
    }

    /** The message validate() refuses this object with. */
    private static String refusal(JsonObject json) {
        return assertThrows(IllegalArgumentException.class, config(json)::validate).getMessage();
    }

    @Test
    void everyKeyIsRead() {
        ApplicationsConfig config = config(valid());
        assertDoesNotThrow(config::validate);
        assertTrue(config.isEnabled());
        assertEquals(APPLY, config.getApplyChannelId());
        assertEquals(RESULTS, config.getResultsChannelId());
        assertEquals(STAFF, config.getStaffChannelId());
        assertEquals(Arrays.asList("Apply here.", "The screenshot must show your name."), config.getText());
        assertEquals("lp user $args parent add member", config.getPromoteCommand());
        assertEquals(2, config.getServers().size());
        assertEquals("a5", config.getServers().get(0).getId());
        assertEquals("gtnh", config.getServers().get(1).getId());
    }

    @Test
    void anEmptyObjectIsSwitchedOffWithDefaults() {
        ApplicationsConfig config = config(new JsonObject());
        assertFalse(config.isEnabled());
        assertTrue(config.getText().isEmpty());
        assertTrue(config.getServers().isEmpty());
        assertEquals("ranks add $args member", config.getPromoteCommand());
    }

    @Test
    void textAndPromoteCommandMayBeLeftOut() {
        JsonObject json = valid();
        json.remove("text");
        json.remove("promote_command");
        assertDoesNotThrow(config(json)::validate);
    }

    @Test
    void eachChannelIdIsNeeded() {
        JsonObject json = valid();
        json.remove("apply_channel_id");
        assertEquals("applications.apply_channel_id must be a channel id, digits only, is null", refusal(json));

        json = valid();
        json.remove("results_channel_id");
        assertEquals("applications.results_channel_id must be a channel id, digits only, is null", refusal(json));

        json = valid();
        json.remove("staff_channel_id");
        assertEquals("applications.staff_channel_id must be a channel id, digits only, is null", refusal(json));
    }

    @Test
    void aChannelIdThatIsNotANumberIsRefused() {
        for (String key : Arrays.asList("apply_channel_id", "results_channel_id", "staff_channel_id")) {
            for (String id : Arrays.asList("", "#apply", "123 456", "<#" + APPLY + ">")) {
                JsonObject json = valid();
                json.addProperty(key, id);
                assertEquals("applications." + key + " must be a channel id, digits only, is " + id, refusal(json));
            }
        }
    }

    @Test
    void theStaffChannelIsNotTheApplyChannel() {
        JsonObject json = valid();
        json.addProperty("staff_channel_id", APPLY);
        assertEquals("applications.staff_channel_id must not be the apply channel", refusal(json));
    }

    @Test
    void theStaffChannelIsNotTheResultsChannel() {
        JsonObject json = valid();
        json.addProperty("staff_channel_id", RESULTS);
        assertEquals("applications.staff_channel_id must not be the results channel", refusal(json));
    }

    @Test
    void theResultsChannelMayBeTheApplyChannel() {
        JsonObject json = valid();
        json.addProperty("results_channel_id", APPLY);
        assertDoesNotThrow(config(json)::validate);
    }

    @Test
    void aPromoteCommandWithoutArgsIsRefused() {
        JsonObject json = valid();
        json.addProperty("promote_command", "ranks add member");
        assertEquals("applications.promote_command must contain $args, is ranks add member", refusal(json));

        json.add("promote_command", JsonNull.INSTANCE);
        assertEquals("applications.promote_command must contain $args, is null", refusal(json));
    }

    @Test
    void aNullLineOfTextIsRefused() {
        JsonObject json = valid();
        JsonArray text = lines("Apply here.");
        text.add(JsonNull.INSTANCE);
        json.add("text", text);
        assertEquals("applications.text must hold text, has null", refusal(json));
    }

    @Test
    void textIsAtMostOneMessageWithItsLineBreaks() {
        JsonObject json = valid();
        // 1000 + 1 line break + 999
        json.add("text", lines(letters(1000), letters(ApplicationsConfig.MAX_TEXT - 1001)));
        assertDoesNotThrow(config(json)::validate);

        json.add("text", lines(letters(1000), letters(ApplicationsConfig.MAX_TEXT - 1000)));
        assertEquals("applications.text must be at most 2000 characters in all, is 2001", refusal(json));
    }

    @Test
    void atLeastOneServerIsNeeded() {
        JsonObject json = valid();
        json.remove("servers");
        assertEquals("applications.servers must list at least one server", refusal(json));

        json.add("servers", new JsonArray());
        assertEquals("applications.servers must list at least one server", refusal(json));
    }

    @Test
    void atMostOnePickListOfServers() {
        JsonObject json = valid();
        json.add("servers", servers(ApplicationsConfig.MAX_SERVERS));
        assertDoesNotThrow(config(json)::validate);

        json.add("servers", servers(ApplicationsConfig.MAX_SERVERS + 1));
        assertEquals("applications.servers must list at most 25 servers, has 26", refusal(json));
    }

    @Test
    void aNullServerIsRefused() {
        JsonObject json = valid();
        JsonArray servers = servers(server("a5"));
        servers.add(JsonNull.INSTANCE);
        json.add("servers", servers);
        assertEquals("applications.servers must hold servers, has null", refusal(json));
    }

    @Test
    void aServerThatIsNotValidIsRefused() {
        JsonObject json = valid();
        JsonObject noRole = server("gtnh");
        noRole.remove("role_id");
        json.add("servers", servers(server("a5"), noRole));
        assertEquals("applications.servers needs a role_id that is not null and only digits, has null",
                refusal(json));
    }

    @Test
    void aServerListedTwiceIsRefused() {
        JsonObject json = valid();
        json.add("servers", servers(server("a5"), server("gtnh"), server("a5")));
        assertEquals("applications.servers lists a5 twice", refusal(json));
    }

    @Test
    void aServerIsFoundByItsId() {
        ApplicationsConfig config = config(valid());
        assertEquals("Server a5", config.server("a5").getName());
        assertEquals("Server gtnh", config.server("gtnh").getName());
    }

    @Test
    void anIdTheConfigDoesNotListFindsNoServer() {
        ApplicationsConfig config = config(valid());
        assertNull(config.server("e2"));
        assertNull(config.server("A5"));
        assertNull(config.server(""));
        assertNull(config.server(null));
        assertNull(config(new JsonObject()).server("a5"));
    }
}
