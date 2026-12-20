package club.moddedminecraft.polychat3.server.modules.discord.applications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import club.moddedminecraft.polychat3.server.modules.discord.ModerationFormats;

/** What the Apply form sent back, and which reply refuses it. */
class ApplicationChecksTest {
    /** The largest file the bot may post, as Discord gives it for a server without boosts. */
    private static final long LIMIT = 10L * 1024 * 1024;
    private static final List<String> A5 = Collections.singletonList("a5");

    private static final ApplicationsConfig CONFIG = new Gson().fromJson("{\"enabled\":true,"
            + "\"apply_channel_id\":\"1\",\"results_channel_id\":\"2\",\"staff_channel_id\":\"3\",\"servers\":["
            + "{\"id\":\"a5\",\"name\":\"All the Mods 5\",\"role_id\":\"4\"},"
            + "{\"id\":\"gtnh\",\"name\":\"GregTech New Horizons\",\"role_id\":\"5\"}]}", ApplicationsConfig.class);

    /** The reply for a form with this name and these servers, and one image of 1 MB. */
    private static String refusal(String name, List<String> chosen) {
        return ApplicationChecks.refusal(CONFIG, name, chosen, 1, true, 1024 * 1024, LIMIT);
    }

    @Test
    void aFormWithANameAServerFromTheListAndOneImageIsTaken() {
        assertNull(refusal("Steve", A5));
        assertNull(refusal("Steve_2", Collections.singletonList("gtnh")));
        assertNull(refusal("a", A5));
        assertNull(refusal("abcdefghijklmnop", A5));
    }

    @Test
    void aNameAGameWouldNotTakeIsRefused() {
        assertEquals(ModerationFormats.notAName(), refusal(null, A5));
        assertEquals(ModerationFormats.notAName(), refusal("", A5));
        assertEquals(ModerationFormats.notAName(), refusal("abcdefghijklmnopq", A5));
        assertEquals(ModerationFormats.notAName(), refusal("Steve Jobs", A5));
        assertEquals(ModerationFormats.notAName(), refusal("@everyone", A5));
    }

    @Test
    void aNameThatWouldRunASecondCommandIsRefused() {
        assertEquals(ModerationFormats.notAName(), refusal("Steve; op Steve", A5));
        assertEquals(ModerationFormats.notAName(), refusal("Steve\nop Steve", A5));
        assertEquals(ModerationFormats.notAName(), refusal("$args", A5));
    }

    @Test
    void exactlyOneServerFromTheConfigMustBePicked() {
        assertEquals(ApplicationFormats.notAServer(), refusal("Steve", Collections.<String>emptyList()));
        assertEquals(ApplicationFormats.notAServer(), refusal("Steve", Arrays.asList("a5", "gtnh")));
        assertEquals(ApplicationFormats.notAServer(), refusal("Steve", Collections.singletonList("e2")));
        assertEquals(ApplicationFormats.notAServer(), refusal("Steve", Collections.singletonList("A5")));
        assertEquals(ApplicationFormats.notAServer(), refusal("Steve", Collections.singletonList("")));
    }

    @Test
    void exactlyOneFileMustBeAttached() {
        assertEquals(ApplicationFormats.oneScreenshot(),
                ApplicationChecks.refusal(CONFIG, "Steve", A5, 0, false, 0, LIMIT));
        assertEquals(ApplicationFormats.oneScreenshot(),
                ApplicationChecks.refusal(CONFIG, "Steve", A5, 2, true, 1024, LIMIT));
    }

    @Test
    void theFileMustBeAnImage() {
        assertEquals(ApplicationFormats.notAnImage(),
                ApplicationChecks.refusal(CONFIG, "Steve", A5, 1, false, 1024, LIMIT));
    }

    @Test
    void theFileMayBeAsLargeAsTheBotMayPostButNotLarger() {
        assertNull(ApplicationChecks.refusal(CONFIG, "Steve", A5, 1, true, LIMIT, LIMIT));
        assertEquals(ApplicationFormats.tooLarge(LIMIT),
                ApplicationChecks.refusal(CONFIG, "Steve", A5, 1, true, LIMIT + 1, LIMIT));
        assertEquals("That screenshot is too large. The limit here is 10 MB.", ApplicationFormats.tooLarge(LIMIT));
    }

    @Test
    void theFirstThingWrongIsTheOneNamed() {
        assertEquals(ModerationFormats.notAName(),
                ApplicationChecks.refusal(CONFIG, "no name", Collections.<String>emptyList(), 0, false, 0, LIMIT));
        assertEquals(ApplicationFormats.notAServer(),
                ApplicationChecks.refusal(CONFIG, "Steve", Collections.<String>emptyList(), 0, false, 0, LIMIT));
    }
}
