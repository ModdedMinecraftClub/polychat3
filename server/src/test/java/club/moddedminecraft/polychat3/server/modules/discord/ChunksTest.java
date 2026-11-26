package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Long text is cut into pieces that fit, and nothing is lost or reordered on the way. */
class ChunksTest {
    @Test
    void emptyTextGivesNoPieces() {
        assertEquals(Collections.emptyList(), Chunks.split("", 5));
    }

    @Test
    void textThatFitsIsOnePiece() {
        assertEquals(Collections.singletonList("abc"), Chunks.split("abc", 5));
    }

    @Test
    void textExactlyAtTheLimitIsOnePiece() {
        assertEquals(Collections.singletonList("abcde"), Chunks.split("abcde", 5));
    }

    @Test
    void oneCharacterOverTheLimitGivesASecondPiece() {
        assertEquals(Arrays.asList("abcde", "f"), Chunks.split("abcdef", 5));
    }

    @Test
    void longTextIsCutEveryLimitCharacters() {
        assertEquals(Arrays.asList("ab", "cd", "ef", "g"), Chunks.split("abcdefg", 2));
    }

    @Test
    void aPieceEndsAfterItsLastLineBreak() {
        assertEquals(Arrays.asList("ab\n", "cd\n", "ef"), Chunks.split("ab\ncd\nef", 4));
    }

    @Test
    void aLineBreakAsTheLastCharacterThatFitsIsUsed() {
        assertEquals(Arrays.asList("abcd\n", "ef"), Chunks.split("abcd\nef", 5));
    }

    @Test
    void aLineLongerThanTheLimitIsCutAtTheLimit() {
        // The second piece has no line break of its own, and the one before it must not pull the cut backwards
        assertEquals(Arrays.asList("a\n", "bcd", "efg", "h"), Chunks.split("a\nbcdefgh", 3));
    }

    @Test
    void theLastPieceIsNotCutAtALineBreak() {
        assertEquals(Collections.singletonList("ab\ncd"), Chunks.split("ab\ncd", 10));
        assertEquals(Arrays.asList("abcde", "\nfg"), Chunks.split("abcde\nfg", 5));
    }

    @Test
    void linesJoinedAreTheTextAgainAndEachPieceFits() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            text.append("Dim ").append(i).append(": Mean tick time: 0.123 ms. Mean TPS: 20.000\n");
        }
        List<String> pieces = Chunks.split(text.toString(), 1900);
        for (String piece : pieces) {
            assertTrue(piece.length() <= 1900, "a piece of " + piece.length() + " characters");
            assertTrue(piece.endsWith("\n"), "a piece that ends inside a line");
        }
        assertEquals(text.toString(), String.join("", pieces));
    }

    @Test
    void thePiecesJoinedAreTheTextAgainAndEachFits() {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            text.append((char) ('a' + i % 26));
        }
        List<String> pieces = Chunks.split(text.toString(), 1900);
        assertEquals(3, pieces.size());
        for (String piece : pieces) {
            assertTrue(piece.length() <= 1900, "a piece of " + piece.length() + " characters");
        }
        assertEquals(text.toString(), String.join("", pieces));
    }
}
