package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** What a Discord message looks like by the time it reaches the game servers. */
class SanitiserTest {

    @Test
    void ordinaryTextIsLeftAlone() {
        assertEquals("hi from Discord", Sanitiser.clean("hi from Discord", 0));
    }

    @Test
    void lineBreaksAndRunsOfSpacesBecomeOneSpace() {
        assertEquals("one two three four", Sanitiser.clean("one\ntwo\r\n\r\nthree \t  four", 0));
    }

    @Test
    void spacesAtTheEndsAreCut() {
        assertEquals("hello", Sanitiser.clean("  hello \n", 0));
    }

    @Test
    void minecraftColourCodesAreRemoved() {
        assertEquals("red and bold", Sanitiser.clean("§cred and §lbold", 0));
        assertEquals("end", Sanitiser.clean("end§", 0));
    }

    @Test
    void eachAttachmentShowsAfterTheText() {
        assertEquals("look [attachment]", Sanitiser.clean("look", 1));
        assertEquals("look [attachment] [attachment]", Sanitiser.clean("look", 2));
    }

    @Test
    void anAttachmentAloneNeedsNoSpace() {
        assertEquals("[attachment]", Sanitiser.clean("", 1));
    }

    @Test
    void nothingToShowIsEmpty() {
        assertEquals("", Sanitiser.clean("", 0));
        assertEquals("", Sanitiser.clean(" \n ", 0));
    }
}
