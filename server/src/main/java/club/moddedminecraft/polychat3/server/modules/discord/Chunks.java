package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.List;

/** Cuts long text into pieces that each fit in one Discord message. */
final class Chunks {
    private Chunks() {

    }

    /**
     * Cuts text into pieces of at most limit characters, in order. A piece ends just after its last line break when
     * it has one, so lines stay whole; a line longer than limit is cut at the limit. Joined together, the pieces
     * are the text again.
     *
     * @return the pieces; an empty list for empty text.
     */
    static List<String> split(String text, int limit) {
        List<String> pieces = new ArrayList<>();
        int start = 0;

        while (start < text.length()) {
            int end = Math.min(text.length(), start + limit);
            if (end < text.length()) {
                int lineBreak = text.lastIndexOf("\n", end - 1);
                // Not after start: no line break in this piece (-1, or one from an earlier piece), so cut at the limit
                if (lineBreak > start) {
                    end = lineBreak + 1;
                }
            }
            pieces.add(text.substring(start, end));
            start = end;
        }
        return pieces;
    }
}
