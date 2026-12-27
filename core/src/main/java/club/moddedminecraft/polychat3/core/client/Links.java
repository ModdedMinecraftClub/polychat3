package club.moddedminecraft.polychat3.core.client;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Turns a line with web addresses in it into the JSON that Minecraft's {@code tellraw} command takes, so players can
 * click them. Go!Agnostic's sendMessage only sends plain text, which the game never makes clickable.
 */
public final class Links {
    /** A web address. The last character can't be punctuation, so "see https://a.b/c." leaves the full stop out. */
    private static final Pattern URL = Pattern.compile("https?://\\S*[^\\s.,;:!?'\")\\]]");

    private Links() {
    }

    /** Whether the line has a web address anywhere in it. */
    public static boolean in(String line) {
        return URL.matcher(line).find();
    }

    /** The line as tellraw JSON: the same text in the same order, with each web address as a link. */
    public static String json(String line) {
        JsonArray pieces = new JsonArray();
        Matcher matcher = URL.matcher(line);
        // Where the text not yet added to pieces starts
        int done = 0;

        while (matcher.find()) {
            pieces.add(plain(line.substring(done, matcher.start())));
            pieces.add(link(matcher.group()));
            done = matcher.end();
        }
        pieces.add(plain(line.substring(done)));

        JsonObject root = new JsonObject();
        root.addProperty("text", "");
        root.add("extra", pieces);
        return root.toString();
    }

    /** A piece of ordinary text. */
    private static JsonObject plain(String text) {
        JsonObject piece = new JsonObject();
        piece.addProperty("text", text);
        return piece;
    }

    /** A web address, blue and underlined, that opens when clicked. The game asks the player first. */
    private static JsonObject link(String url) {
        JsonObject click = new JsonObject();
        click.addProperty("action", "open_url");
        click.addProperty("value", url);

        JsonObject piece = plain(url);
        piece.addProperty("color", "blue");
        piece.addProperty("underlined", true);
        piece.add("clickEvent", click);
        return piece;
    }
}
