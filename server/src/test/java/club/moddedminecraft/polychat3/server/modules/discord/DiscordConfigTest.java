package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** Which config files validate() lets through, read from JSON the way the hub reads the real file. */
class DiscordConfigTest {
    /** The two keys every config needs, without the closing bracket, so a test can add more. */
    private static final String REQUIRED = "{\"bot_token\":\"secret-token\",\"chat_channel_id\":\"123456789012345678\"";

    private static DiscordConfig config(String json) {
        return new Gson().fromJson(json, DiscordConfig.class);
    }

    @Test
    void aConfigFromBeforeTheInfoChannelStillPasses() {
        DiscordConfig config = config(REQUIRED + "}");
        assertDoesNotThrow(config::validate);
        assertNull(config.getInfoChannelId());
        assertFalse(config.hasInfoChannel());
    }

    @Test
    void anEmptyInfoChannelIdPasses() {
        // The default file leaves it empty, which means no info message
        DiscordConfig config = config(REQUIRED + ",\"info_channel_id\":\"\"}");
        assertDoesNotThrow(config::validate);
        assertEquals("", config.getInfoChannelId());
        assertFalse(config.hasInfoChannel());
    }

    @Test
    void anInfoChannelIdOfDigitsPasses() {
        DiscordConfig config = config(REQUIRED + ",\"info_channel_id\":\"987654321098765432\"}");
        assertDoesNotThrow(config::validate);
        assertEquals("987654321098765432", config.getInfoChannelId());
        assertTrue(config.hasInfoChannel());
    }

    @Test
    void anInfoChannelIdThatIsNotDigitsIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_channel_id\":\"#info\"}")::validate);
        assertEquals("info_channel_id must be a channel id, digits only, is #info", refused.getMessage());
        assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_channel_id\":\" 987654321098765432\"}")::validate);
    }

    @Test
    void theInfoChannelMayNotBeTheChatChannel() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_channel_id\":\"123456789012345678\"}")::validate);
        assertEquals("info_channel_id must not be the chat channel", refused.getMessage());
    }

    @Test
    void infoTextIsEmptyWhenTheKeyIsMissing() {
        DiscordConfig config = config(REQUIRED + "}");
        assertDoesNotThrow(config::validate);
        assertTrue(config.getInfoText().isEmpty());
    }

    @Test
    void infoTextKeepsItsLinesInOrder() {
        DiscordConfig config = config(
                REQUIRED + ",\"info_text\":[\"Welcome\",\"\",\"Rules: <https://example.com>\"]}");
        assertDoesNotThrow(config::validate);
        assertEquals(Arrays.asList("Welcome", "", "Rules: <https://example.com>"), config.getInfoText());
    }

    @Test
    void aNullLineOfInfoTextIsRefused() {
        // What a trailing comma in the list leaves behind
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_text\":[\"Welcome\",null]}")::validate);
        assertEquals("info_text must hold text, has null", refused.getMessage());
    }

    @Test
    void infoTextMayFillOneMessageButNotMore() {
        // Two lines and the line break between them: 1000 + 1 + 999 is exactly the limit
        String fits = ",\"info_text\":[\"" + repeat('a', 1000) + "\",\"" + repeat('b', 999) + "\"]}";
        assertDoesNotThrow(config(REQUIRED + fits)::validate);
        String tooLong = ",\"info_text\":[\"" + repeat('a', 1000) + "\",\"" + repeat('b', 1000) + "\"]}";
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + tooLong)::validate);
        assertEquals("info_text must be at most 2000 characters in all, is 2001", refused.getMessage());
    }

    @Test
    void infoServersAreEmptyWhenTheKeyIsMissing() {
        DiscordConfig config = config(REQUIRED + "}");
        assertDoesNotThrow(config::validate);
        assertTrue(config.getInfoServers().isEmpty());
    }

    @Test
    void infoServersKeepTheirOrder() {
        DiscordConfig config = config(REQUIRED + ",\"info_servers\":[{\"id\":\"gtnh\",\"minecraft\":\"1.7.10\"},"
                + "{\"id\":\"a5\",\"name\":\"All the Mods 5\"}]}");
        assertDoesNotThrow(config::validate);
        assertEquals(2, config.getInfoServers().size());
        assertEquals("gtnh", config.getInfoServers().get(0).getId());
        assertEquals("1.7.10", config.getInfoServers().get(0).getMinecraft());
        assertEquals("a5", config.getInfoServers().get(1).getId());
        assertEquals("All the Mods 5", config.getInfoServers().get(1).getName());
    }

    @Test
    void aNullInfoServerIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_servers\":[{\"id\":\"a5\"},null]}")::validate);
        assertEquals("info_servers must hold servers, has null", refused.getMessage());
    }

    @Test
    void anInfoServerWithABadIdIsRefused() {
        assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_servers\":[{\"id\":\"a5\"},{\"name\":\"No id\"}]}")::validate);
        assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_servers\":[{\"id\":\"All The Mods\"}]}")::validate);
    }

    @Test
    void anInfoServerListedTwiceIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_servers\":[{\"id\":\"a5\"},{\"id\":\"gtnh\"},{\"id\":\"a5\"}]}")::validate);
        assertEquals("info_servers lists a5 twice", refused.getMessage());
    }

    @Test
    void infoLinksAreEmptyWhenTheKeyIsMissing() {
        DiscordConfig config = config(REQUIRED + "}");
        assertDoesNotThrow(config::validate);
        assertTrue(config.getInfoLinks().isEmpty());
    }

    @Test
    void infoLinksKeepTheirOrder() {
        DiscordConfig config = config(REQUIRED + ",\"info_links\":[{\"label\":\"Rules\","
                + "\"url\":\"https://example.com/rules\"},{\"label\":\"Website\",\"url\":\"https://example.com\"}]}");
        assertDoesNotThrow(config::validate);
        assertEquals(2, config.getInfoLinks().size());
        assertEquals("Rules", config.getInfoLinks().get(0).getLabel());
        assertEquals("https://example.com/rules", config.getInfoLinks().get(0).getUrl());
        assertEquals("Website", config.getInfoLinks().get(1).getLabel());
    }

    @Test
    void aNullInfoLinkIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class, config(REQUIRED
                + ",\"info_links\":[{\"label\":\"Rules\",\"url\":\"https://example.com\"},null]}")::validate);
        assertEquals("info_links must hold links, has null", refused.getMessage());
    }

    @Test
    void anInfoLinkThatIsNotValidIsRefused() {
        assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_links\":[{\"label\":\"Rules\"}]}")::validate);
        assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"info_links\":[{\"label\":\"Rules\",\"url\":\"example.com\"}]}")::validate);
    }

    /** A config with this many valid links. */
    private static DiscordConfig withLinks(int count) {
        StringBuilder links = new StringBuilder();
        for (int i = 0; i < count; i++) {
            links.append(i == 0 ? "" : ",").append("{\"label\":\"Link ").append(i)
                    .append("\",\"url\":\"https://example.com/").append(i).append("\"}");
        }
        return config(REQUIRED + ",\"info_links\":[" + links + "]}");
    }

    @Test
    void infoLinksMayFillFiveRowsOfButtonsButNotMore() {
        assertDoesNotThrow(withLinks(DiscordConfig.MAX_INFO_LINKS)::validate);
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                withLinks(DiscordConfig.MAX_INFO_LINKS + 1)::validate);
        assertEquals("info_links must hold at most 25 links, has 26", refused.getMessage());
    }

    private static String repeat(char letter, int times) {
        char[] letters = new char[times];
        Arrays.fill(letters, letter);
        return new String(letters);
    }

    @Test
    void aMissingTokenOrChatChannelIsRefusedWithoutShowingTheToken() {
        assertThrows(IllegalArgumentException.class, config("{\"chat_channel_id\":\"1\"}")::validate);
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config("{\"bot_token\":\"secret-token\",\"chat_channel_id\":\"general\"}")::validate);
        assertFalse(refused.getMessage().contains("secret-token"));
    }

    @Test
    void theSameFileReadTwiceNeedsNoRestart() {
        String json = REQUIRED + ",\"info_channel_id\":\"987654321098765432\"}";
        assertEquals(Collections.emptyList(), config(json).needRestart(config(json)));
    }

    @Test
    void aChangedTokenNeedsARestartAndIsNamedByItsKeyNotItsValue() {
        DiscordConfig loaded = config("{\"bot_token\":\"other-token\",\"chat_channel_id\":\"123456789012345678\"}");
        List<String> keys = config(REQUIRED + "}").needRestart(loaded);
        assertEquals(Collections.singletonList("bot_token"), keys);
    }

    @Test
    void aChangedChatChannelNeedsARestart() {
        DiscordConfig loaded = config("{\"bot_token\":\"secret-token\",\"chat_channel_id\":\"111111111111111111\"}");
        assertEquals(Collections.singletonList("chat_channel_id"), config(REQUIRED + "}").needRestart(loaded));
    }

    @Test
    void anInfoChannelAddedChangedOrRemovedNeedsARestart() {
        DiscordConfig none = config(REQUIRED + "}");
        DiscordConfig one = config(REQUIRED + ",\"info_channel_id\":\"987654321098765432\"}");
        DiscordConfig other = config(REQUIRED + ",\"info_channel_id\":\"222222222222222222\"}");
        assertEquals(Collections.singletonList("info_channel_id"), none.needRestart(one));
        assertEquals(Collections.singletonList("info_channel_id"), one.needRestart(other));
        assertEquals(Collections.singletonList("info_channel_id"), one.needRestart(none));
    }

    @Test
    void aMissingInfoChannelAndAnEmptyOneAreTheSame() {
        DiscordConfig missing = config(REQUIRED + "}");
        DiscordConfig empty = config(REQUIRED + ",\"info_channel_id\":\"\"}");
        assertEquals(Collections.emptyList(), missing.needRestart(empty));
        assertEquals(Collections.emptyList(), empty.needRestart(missing));
    }

    @Test
    void everySettingThatNeedsARestartIsNamedInTheFilesOrder() {
        DiscordConfig loaded = config("{\"bot_token\":\"other-token\",\"chat_channel_id\":\"111111111111111111\","
                + "\"info_channel_id\":\"987654321098765432\"}");
        assertEquals(Arrays.asList("bot_token", "chat_channel_id", "info_channel_id"),
                config(REQUIRED + "}").needRestart(loaded));
    }

    @Test
    void settingsAReloadAppliesNeedNoRestart() {
        DiscordConfig loaded = config(REQUIRED + ",\"admin_role_ids\":[\"333333333333333333\"],"
                + "\"info_text\":[\"Welcome\"],\"info_servers\":[{\"id\":\"a5\"}],"
                + "\"info_links\":[{\"label\":\"Site\",\"url\":\"https://example.com\"}]}");
        assertEquals(Collections.emptyList(), config(REQUIRED + "}").needRestart(loaded));
    }

    @Test
    void aConfigFromBeforeModeratorRolesHasNone() {
        DiscordConfig config = config(REQUIRED + "}");
        assertDoesNotThrow(config::validate);
        assertEquals(Collections.emptyList(), config.getModeratorRoleIds());
    }

    @Test
    void moderatorRoleIdsOfDigitsPass() {
        DiscordConfig config = config(REQUIRED + ",\"moderator_role_ids\":[\"444444444444444444\",\"5\"]}");
        assertDoesNotThrow(config::validate);
        assertEquals(Arrays.asList("444444444444444444", "5"), config.getModeratorRoleIds());
    }

    @Test
    void aModeratorRoleIdThatIsNotDigitsIsRefused() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"moderator_role_ids\":[\"444444444444444444\",\"@mods\"]}")::validate);
        assertEquals("moderator_role_ids must hold role ids, digits only, has @mods", refused.getMessage());
        refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"moderator_role_ids\":[null]}")::validate);
        assertEquals("moderator_role_ids must hold role ids, digits only, has null", refused.getMessage());
    }

    @Test
    void gameModerationIsOffUnlessTheFileSwitchesItOn() {
        assertFalse(config(REQUIRED + "}").isGameModeration());
        assertFalse(config(REQUIRED + ",\"game_moderation\":{}}").isGameModeration());
        assertFalse(config(REQUIRED + ",\"game_moderation\":{\"enabled\":false}}").isGameModeration());
        DiscordConfig on = config(REQUIRED + ",\"game_moderation\":{\"enabled\":true}}");
        assertDoesNotThrow(on::validate);
        assertTrue(on.isGameModeration());
    }

    @Test
    void switchingGameModerationNeedsARestart() {
        DiscordConfig on = config(REQUIRED + ",\"game_moderation\":{\"enabled\":true}}");
        DiscordConfig off = config(REQUIRED + ",\"game_moderation\":{\"enabled\":false}}");
        DiscordConfig missing = config(REQUIRED + "}");
        List<String> key = Collections.singletonList("game_moderation.enabled");
        assertEquals(key, off.needRestart(on));
        assertEquals(key, on.needRestart(off));
        // A file from before the feature has no object at all, which is the same as off
        assertEquals(key, missing.needRestart(on));
        assertEquals(key, on.needRestart(missing));
        assertEquals(Collections.emptyList(), missing.needRestart(off));
        assertEquals(Collections.emptyList(), on.needRestart(on));
    }

    @Test
    void moderatorRolesFollowAReload() {
        DiscordConfig loaded = config(REQUIRED + ",\"moderator_role_ids\":[\"444444444444444444\"]}");
        assertEquals(Collections.emptyList(), config(REQUIRED + "}").needRestart(loaded));
    }

    /** An "applications" object that is switched on and passes its own validate(). */
    private static final String APPLICATIONS = "{\"enabled\":true,\"apply_channel_id\":\"555555555555555555\","
            + "\"results_channel_id\":\"666666666666666666\",\"staff_channel_id\":\"777777777777777777\","
            + "\"servers\":[{\"id\":\"a5\",\"name\":\"All the Mods 5\",\"role_id\":\"888888888888888888\"}]}";

    @Test
    void applicationsAreOffUnlessTheFileSwitchesThemOn() {
        DiscordConfig missing = config(REQUIRED + "}");
        assertFalse(missing.isApplications());
        assertNull(missing.getApplications());
        assertFalse(config(REQUIRED + ",\"applications\":{}}").isApplications());
        assertFalse(config(REQUIRED + ",\"applications\":{\"enabled\":false}}").isApplications());

        DiscordConfig on = config(REQUIRED + ",\"applications\":" + APPLICATIONS + "}");
        assertDoesNotThrow(on::validate);
        assertTrue(on.isApplications());
        assertEquals("555555555555555555", on.getApplications().getApplyChannelId());
    }

    @Test
    void applicationsThatAreOffNeedNoOtherKey() {
        assertDoesNotThrow(config(REQUIRED + "}")::validate);
        assertDoesNotThrow(config(REQUIRED + ",\"applications\":{}}")::validate);
        assertDoesNotThrow(config(REQUIRED + ",\"applications\":{\"enabled\":false}}")::validate);
        // Nothing in it is checked while it is off, so a half-written object does not stop the hub
        assertDoesNotThrow(config(REQUIRED
                + ",\"applications\":{\"enabled\":false,\"apply_channel_id\":\"#apply\",\"servers\":[null]}}")::validate);
    }

    @Test
    void applicationsThatAreOnAreChecked() {
        IllegalArgumentException refused = assertThrows(IllegalArgumentException.class,
                config(REQUIRED + ",\"applications\":{\"enabled\":true}}")::validate);
        assertEquals("applications.apply_channel_id must be a channel id, digits only, is null",
                refused.getMessage());
    }

    @Test
    void switchingApplicationsNeedsARestart() {
        DiscordConfig on = config(REQUIRED + ",\"applications\":" + APPLICATIONS + "}");
        DiscordConfig off = config(REQUIRED + ",\"applications\":{\"enabled\":false}}");
        DiscordConfig missing = config(REQUIRED + "}");
        List<String> key = Collections.singletonList("applications.enabled");
        assertEquals(key, off.needRestart(on));
        assertEquals(key, on.needRestart(off));
        // A file from before the feature has no object at all, which is the same as off
        assertEquals(key, missing.needRestart(on));
        assertEquals(key, on.needRestart(missing));
        assertEquals(Collections.emptyList(), missing.needRestart(off));
        assertEquals(Collections.emptyList(), off.needRestart(missing));
        assertEquals(Collections.emptyList(), on.needRestart(on));
    }

    @Test
    void aChangedApplicationsChannelNeedsARestart() {
        DiscordConfig on = config(REQUIRED + ",\"applications\":" + APPLICATIONS + "}");
        assertEquals(Collections.singletonList("applications.apply_channel_id"), on.needRestart(config(REQUIRED
                + ",\"applications\":" + APPLICATIONS.replace("555555555555555555", "999999999999999999") + "}")));
        assertEquals(Collections.singletonList("applications.results_channel_id"), on.needRestart(config(REQUIRED
                + ",\"applications\":" + APPLICATIONS.replace("666666666666666666", "999999999999999999") + "}")));
        assertEquals(Collections.singletonList("applications.staff_channel_id"), on.needRestart(config(REQUIRED
                + ",\"applications\":" + APPLICATIONS.replace("777777777777777777", "999999999999999999") + "}")));
    }

    @Test
    void everyChangedApplicationsChannelIsNamedInTheFilesOrder() {
        DiscordConfig on = config(REQUIRED + ",\"applications\":" + APPLICATIONS + "}");
        DiscordConfig loaded = config(REQUIRED + ",\"applications\":" + APPLICATIONS
                .replace("555555555555555555", "111111111111111111")
                .replace("666666666666666666", "222222222222222222")
                .replace("777777777777777777", "333333333333333333") + "}");
        assertEquals(Arrays.asList("applications.apply_channel_id", "applications.results_channel_id",
                "applications.staff_channel_id"), on.needRestart(loaded));
    }

    @Test
    void channelsOfApplicationsThatAreOffNeedNoRestart() {
        DiscordConfig off = config(REQUIRED + ",\"applications\":{\"enabled\":false,"
                + "\"apply_channel_id\":\"555555555555555555\"}}");
        DiscordConfig loaded = config(REQUIRED + ",\"applications\":{\"enabled\":false,"
                + "\"apply_channel_id\":\"999999999999999999\"}}");
        assertEquals(Collections.emptyList(), off.needRestart(loaded));
    }

    @Test
    void theRestOfApplicationsFollowsAReload() {
        DiscordConfig on = config(REQUIRED + ",\"applications\":" + APPLICATIONS + "}");
        DiscordConfig loaded = config(REQUIRED + ",\"applications\":" + APPLICATIONS
                .replace("\"servers\"", "\"text\":[\"Apply here.\"],\"promote_command\":\"rank $args\",\"servers\"")
                .replace("All the Mods 5", "ATM 5") + "}");
        assertDoesNotThrow(loaded::validate);
        assertEquals(Collections.emptyList(), on.needRestart(loaded));
    }
}
