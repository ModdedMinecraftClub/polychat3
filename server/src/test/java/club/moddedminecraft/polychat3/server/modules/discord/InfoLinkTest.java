package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

/** One entry of info_links, read from JSON the way the hub reads the real file. */
class InfoLinkTest {
    private static InfoLink link(String json) {
        return new Gson().fromJson(json, InfoLink.class);
    }

    /** A link with this label and this url. Neither may hold a quote or a backslash. */
    private static InfoLink link(String label, String url) {
        return link("{\"label\":\"" + label + "\",\"url\":\"" + url + "\"}");
    }

    /** A text of this many letters. */
    private static String letters(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append('a');
        }
        return text.toString();
    }

    private static void refused(InfoLink link) {
        assertThrows(IllegalArgumentException.class, link::validate);
    }

    @Test
    void bothKeysAreRead() {
        InfoLink link = link("Rules", "https://example.com/rules");
        assertDoesNotThrow(link::validate);
        assertEquals("Rules", link.getLabel());
        assertEquals("https://example.com/rules", link.getUrl());
    }

    @Test
    void httpAndHttpsAddressesPass() {
        assertDoesNotThrow(link("Website", "http://example.com")::validate);
        assertDoesNotThrow(link("Website", "https://example.com/a?b=c#d")::validate);
    }

    @Test
    void aLabelAndAUrlOfExactlyTheLimitPass() {
        String url = "https://" + letters(InfoLink.MAX_URL - "https://".length());
        assertDoesNotThrow(link(letters(InfoLink.MAX_LABEL), url)::validate);
    }

    @Test
    void aMissingLabelIsRefused() {
        refused(link("{\"url\":\"https://example.com\"}"));
    }

    @Test
    void anEmptyOrBlankLabelIsRefused() {
        refused(link("", "https://example.com"));
        refused(link("   ", "https://example.com"));
    }

    @Test
    void aLabelLongerThanDiscordTakesIsRefused() {
        refused(link(letters(InfoLink.MAX_LABEL + 1), "https://example.com"));
    }

    @Test
    void aMissingUrlIsRefused() {
        refused(link("{\"label\":\"Rules\"}"));
    }

    @Test
    void aUrlThatIsNotAWebAddressIsRefused() {
        refused(link("Rules", ""));
        refused(link("Rules", "example.com"));
        refused(link("Rules", "ftp://example.com"));
        refused(link("Rules", "javascript:alert(1)"));
        // Nothing after the slashes
        refused(link("Rules", "https://"));
        refused(link("Rules", "https://exam ple.com"));
    }

    @Test
    void aUrlLongerThanDiscordTakesIsRefused() {
        refused(link("Rules", "https://" + letters(InfoLink.MAX_URL)));
    }
}
