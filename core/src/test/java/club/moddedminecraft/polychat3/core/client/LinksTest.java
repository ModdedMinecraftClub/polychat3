package club.moddedminecraft.polychat3.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.junit.jupiter.api.Test;

class LinksTest {
    @Test
    void aLineWithAnAddressIsFound() {
        assertTrue(Links.in("Check out our discord! https://discord.gg/shp95TcbU8"));
        assertTrue(Links.in("http://a.b"));
    }

    @Test
    void aLineWithoutAnAddressIsNot() {
        assertFalse(Links.in("hello"));
        assertFalse(Links.in("discord.gg/shp95TcbU8"));
        assertFalse(Links.in("it starts with https:// and a name"));
    }

    @Test
    void theTextAroundAnAddressStays() {
        assertEquals("Join https://a.b today", text("Join https://a.b today"));
        assertEquals(Collections.singletonList("https://a.b"), links("Join https://a.b today"));
    }

    @Test
    void everyAddressInALineIsALink() {
        String line = "https://a.b and (https://c.d/e?x=1&y=2).";
        assertEquals(line, text(line));
        assertEquals(Arrays.asList("https://a.b", "https://c.d/e?x=1&y=2"), links(line));
    }

    /** A player's chat goes into a console command, so it must stay text whatever it holds. */
    @Test
    void quotesAndBackslashesStayText() {
        String line = "§9[A5] §rSteve: \"},{\"text\":\"x\" \\ https://a.b";
        assertEquals(line, text(line));
        assertEquals(Collections.singletonList("https://a.b"), links(line));
    }

    /** What a player reads: the text of every piece, joined. */
    private static String text(String line) {
        StringBuilder text = new StringBuilder();
        for (JsonElement piece : pieces(line)) {
            text.append(piece.getAsJsonObject().get("text").getAsString());
        }
        return text.toString();
    }

    /** The addresses that open when clicked, in order. */
    private static List<String> links(String line) {
        List<String> links = new ArrayList<>();
        for (JsonElement piece : pieces(line)) {
            JsonObject click = piece.getAsJsonObject().getAsJsonObject("clickEvent");
            if (click != null) {
                assertEquals("open_url", click.get("action").getAsString());
                links.add(click.get("value").getAsString());
            }
        }
        return links;
    }

    private static Iterable<JsonElement> pieces(String line) {
        return JsonParser.parseString(Links.json(line)).getAsJsonObject().getAsJsonArray("extra");
    }
}
