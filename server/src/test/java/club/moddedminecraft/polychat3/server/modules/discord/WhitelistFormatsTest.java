package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.server.hub.WhitelistEntry;

class WhitelistFormatsTest {
    @Test
    void namesAreSplitOnSpacesAndCommas() {
        List<String> names = Arrays.asList("Steve", "Alex", "Zed_1");
        assertEquals(names, WhitelistFormats.names("Steve Alex Zed_1"));
        assertEquals(names, WhitelistFormats.names("  Steve, Alex ,,Zed_1, "));
        assertEquals(Collections.emptyList(), WhitelistFormats.names(" , "));
        assertEquals(Collections.emptyList(), WhitelistFormats.names(""));
    }

    @Test
    void goodNamesAreNotRefused() {
        assertNull(WhitelistFormats.refused(Arrays.asList("Steve", "Alex")));
        assertNull(WhitelistFormats.refused(Collections.nCopies(50, "Steve")));
    }

    @Test
    void aBadNameIsNamedByItsPlaceAndNeverRepeated() {
        String refused = WhitelistFormats.refused(Arrays.asList("Steve", "@everyone"));
        assertTrue(refused.startsWith("Name 2 is not a Minecraft name"), refused);
        assertFalse(refused.contains("everyone"));
    }

    @Test
    void noNamesAndTooManyNamesAreRefused() {
        assertEquals("Give at least one Minecraft name.", WhitelistFormats.refused(Collections.emptyList()));
        assertEquals("That is 51 names. Give at most 50 at once.",
                WhitelistFormats.refused(Collections.nCopies(51, "Steve")));
    }

    @Test
    void doneNamesWhoChangedAndCountsTheRest() {
        assertEquals("Added to the whitelist: Steve, Alex\n1 other was already on the whitelist.\n"
                + "Told 2 game servers. One that isn't running is told when it starts.",
                WhitelistFormats.done(true, 3, Arrays.asList("Steve", "Alex"), 2));
        assertEquals("Removed from the whitelist: Steve\n"
                + "No game server is running. Each one is told when it starts.",
                WhitelistFormats.done(false, 1, Collections.singletonList("Steve"), 0));
    }

    @Test
    void doneSaysWhenNothingChanged() {
        assertEquals("That player is already on the whitelist.",
                WhitelistFormats.done(true, 1, Collections.emptyList(), 0));
        assertEquals("None of the 3 is on the whitelist.", WhitelistFormats.done(false, 3, Collections.emptyList(), 0));
    }

    /** Fifty of the longest names, every character of which Discord formatting may double. */
    @Test
    void theLongestReplyFitsInOneMessage() {
        String text = WhitelistFormats.done(true, 50, Collections.nCopies(50, "________________"), 10);
        assertTrue(text.length() <= DiscordFormats.MESSAGE_LIMIT, text.length() + " characters");
    }

    @Test
    void refusalsListOnlyThePlayersTheServerRefused() {
        CompletableFuture<C2SCommandResult> gone = new CompletableFuture<>();
        gone.completeExceptionally(new IllegalStateException("a5 went offline"));
        List<String> messages = WhitelistFormats.refusals("a5", Arrays.asList("Steve", "Alex", "Zed", "Kim"),
                Arrays.asList(answer(true, "Added Steve"), answer(false, "That player\ndoes not exist\n"), gone,
                        answer(false, "")));
        assertEquals(Collections.singletonList("`[A5]` did not do it for 3 of 4:\nAlex: That player does not exist\n"
                + "Zed: a5 went offline\nKim: no reason given"), messages);
    }

    @Test
    void aServerThatDidEverythingGetsNoMessage() {
        assertEquals(Collections.emptyList(), WhitelistFormats.refusals("a5", Collections.singletonList("Steve"),
                Collections.singletonList(answer(true, "Added Steve"))));
    }

    @Test
    void theListLeavesOutRemovedPlayers() {
        assertEquals(Collections.singletonList("1 player is on the whitelist:\nSteve (<t:100:d>, by <@42>)"),
                WhitelistFormats.list(Arrays.asList(new WhitelistEntry("Alex", "42", 100, true),
                        new WhitelistEntry("Steve", "42", 100, false))));
        assertEquals(Collections.singletonList("Nobody is on the whitelist."),
                WhitelistFormats.list(Collections.singletonList(new WhitelistEntry("Alex", "42", 100, true))));
    }

    private static CompletableFuture<C2SCommandResult> answer(boolean ok, String output) {
        return CompletableFuture.completedFuture(new C2SCommandResult(1, "id", ok, output, false));
    }
}
