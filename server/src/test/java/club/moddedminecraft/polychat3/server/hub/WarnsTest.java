package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WarnsTest {
    private static final String UUID = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
    private static final String MOD = "123456789012345678";

    @TempDir
    Path dir;

    @Test
    void missingFileMeansNobodyWasWarned() throws IOException {
        Warns warns = new Warns(dir.resolve("warns.json"));
        warns.load();
        assertEquals(Collections.emptyList(), warns.of("Steve"));
        assertFalse(Files.exists(dir.resolve("warns.json")), "load must not create the file");
    }

    @Test
    void aWarnKeepsEverythingItWasGiven() throws IOException {
        Warns warns = load("[]");
        Warn warn = warns.add("Steve", UUID, "spamming chat", MOD, 1764800000L);
        assertEquals("Steve", warn.getName());
        assertEquals(UUID, warn.getUuid());
        assertEquals("spamming chat", warn.getReason());
        assertEquals(MOD, warn.getBy());
        assertEquals(1764800000L, warn.getAt());
    }

    /** Nobody has shown the player a warn that was only just made; the hub marks it once a game server did. */
    @Test
    void aNewWarnIsNotToldYet() throws IOException {
        Warns warns = load("[]");
        assertFalse(warns.add("Steve", UUID, "spamming chat", MOD, 100).isTold());
    }

    @Test
    void addGivesBackTheWarnItPutInTheList() throws IOException {
        Warns warns = load("[]");
        Warn warn = warns.add("Steve", null, "spamming chat", "console", 100);
        assertNull(warn.getUuid());
        assertEquals(1, warns.of("Steve").size());
        assertSame(warn, warns.of("Steve").get(0));
    }

    @Test
    void aPlayerCanHaveSeveralWarnsOldestFirst() throws IOException {
        Warns warns = load("[]");
        warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.add("Alex", null, "swearing", MOD, 150);
        warns.add("steve", UUID, "spamming again", "console", 200);
        List<Warn> found = warns.of("STEVE");
        assertEquals(2, found.size(), "same player in any mix of capitals");
        assertEquals("spamming chat", found.get(0).getReason());
        assertEquals("spamming again", found.get(1).getReason());
    }

    @Test
    void ofGivesACopy() throws IOException {
        Warns warns = load("[]");
        warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.of("Steve").clear();
        assertEquals(1, warns.of("Steve").size());
    }

    @Test
    void aWarnIsSavedAndReadBack() throws IOException {
        Warns warns = load("[]");
        warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.add("Steve", null, "spamming again", "console", 200);

        Warns again = new Warns(dir.resolve("warns.json"));
        again.load();
        List<Warn> found = again.of("Steve");
        assertEquals(2, found.size());
        assertEquals(UUID, found.get(0).getUuid());
        assertEquals(MOD, found.get(0).getBy());
        assertEquals(100, found.get(0).getAt());
        assertEquals("spamming again", found.get(1).getReason());
        assertNull(found.get(1).getUuid());
    }

    /** The name and the reason go into a game's console, so add refuses what a frame would be refused for. */
    @Test
    void addRefusesWhatIsNotANameOrAReason() throws IOException {
        Warns warns = load("[]");
        assertThrows(IllegalArgumentException.class, () -> warns.add("@a", null, "spamming chat", MOD, 100));
        assertThrows(IllegalArgumentException.class, () -> warns.add(null, null, "spamming chat", MOD, 100));
        assertThrows(IllegalArgumentException.class, () -> warns.add("Steve", null, "", MOD, 100));
        assertThrows(IllegalArgumentException.class, () -> warns.add("Steve", null, "hi @a", MOD, 100));
        assertThrows(IllegalArgumentException.class, () -> warns.add("Steve", null, "two\nlines", MOD, 100));
        assertThrows(IllegalArgumentException.class, () -> warns.add("Steve", null, null, MOD, 100));
        assertThrows(IllegalArgumentException.class, () -> warns.add("Steve", null, "spamming chat", null, 100));
        assertEquals(Collections.emptyList(), warns.of("Steve"));
        assertEquals("[]", new String(Files.readAllBytes(dir.resolve("warns.json")), StandardCharsets.UTF_8),
                "a refused warn must not touch the file");
    }

    @Test
    void loadReadsWhatAnEarlierHubSaved() throws IOException {
        Warns warns = load("[{\"name\":\"Steve\",\"uuid\":\"" + UUID + "\",\"reason\":\"spamming chat\",\"by\":\""
                + MOD + "\",\"at\":100,\"told\":true}]");
        List<Warn> found = warns.of("Steve");
        assertEquals(1, found.size());
        assertTrue(found.get(0).isTold());
    }

    @Test
    void loadRefusesAFileItCantUse() throws IOException {
        assertThrows(IOException.class, () -> load(""));
        assertThrows(IOException.class, () -> load("{"));
        assertThrows(IOException.class, () -> load("[null]"));
        assertThrows(IOException.class, () -> load("[{\"name\":\"@a\",\"reason\":\"spamming\",\"by\":\"console\"}]"));
        assertThrows(IOException.class, () -> load("[{\"reason\":\"spamming\",\"by\":\"console\"}]"));
        assertThrows(IOException.class, () -> load("[{\"name\":\"Steve\",\"reason\":\"hi @a\",\"by\":\"console\"}]"));
        assertThrows(IOException.class, () -> load("[{\"name\":\"Steve\",\"by\":\"console\"}]"));
        assertThrows(IOException.class, () -> load("[{\"name\":\"Steve\",\"reason\":\"spamming\"}]"));
    }

    @Test
    void untoldGivesOnlyThatPlayersWarnsStillToShow() throws IOException {
        Warns warns = load("[{\"name\":\"Steve\",\"reason\":\"shown already\",\"by\":\"console\",\"at\":50,"
                + "\"told\":true}]");
        warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.add("Alex", null, "swearing", MOD, 150);
        warns.add("steve", UUID, "spamming again", MOD, 200);

        List<Warn> untold = warns.untold("STEVE");
        assertEquals(2, untold.size(), "the told one and Alex's are left out");
        assertEquals("spamming chat", untold.get(0).getReason());
        assertEquals("spamming again", untold.get(1).getReason());
        assertEquals(3, warns.of("Steve").size(), "of still gives the told one too");
    }

    @Test
    void untoldIsEmptyForAPlayerWithNoWarns() throws IOException {
        Warns warns = load("[]");
        warns.add("Alex", null, "swearing", MOD, 150);
        assertEquals(Collections.emptyList(), warns.untold("Steve"));
    }

    @Test
    void untoldGivesACopy() throws IOException {
        Warns warns = load("[]");
        warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.untold("Steve").clear();
        assertEquals(1, warns.untold("Steve").size());
    }

    @Test
    void toldMarksTheWarnAndKeepsTheRestOfIt() throws IOException {
        Warns warns = load("[]");
        Warn warn = warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.told(warn);

        List<Warn> all = warns.of("Steve");
        assertEquals(1, all.size(), "the told warn takes the old one's place; the list doesn't grow");
        assertTrue(all.get(0).isTold());
        assertEquals("Steve", all.get(0).getName());
        assertEquals(UUID, all.get(0).getUuid());
        assertEquals("spamming chat", all.get(0).getReason());
        assertEquals(MOD, all.get(0).getBy());
        assertEquals(100, all.get(0).getAt());
        assertEquals(Collections.emptyList(), warns.untold("Steve"));
    }

    @Test
    void toldMarksOnlyThatWarnAndKeepsTheOrder() throws IOException {
        Warns warns = load("[]");
        warns.add("Steve", UUID, "first", MOD, 100);
        Warn second = warns.add("Steve", UUID, "second", MOD, 200);
        warns.add("Steve", UUID, "third", MOD, 300);
        warns.told(second);

        List<Warn> all = warns.of("Steve");
        assertEquals(3, all.size());
        assertEquals("first", all.get(0).getReason());
        assertEquals("second", all.get(1).getReason());
        assertEquals("third", all.get(2).getReason());
        assertFalse(all.get(0).isTold());
        assertTrue(all.get(1).isTold());
        assertFalse(all.get(2).isTold());
    }

    @Test
    void toldIsSavedAndReadBack() throws IOException {
        Warns warns = load("[]");
        warns.told(warns.add("Steve", UUID, "spamming chat", MOD, 100));

        Warns again = new Warns(dir.resolve("warns.json"));
        again.load();
        assertEquals(1, again.of("Steve").size());
        assertTrue(again.of("Steve").get(0).isTold());
    }

    /**
     * Two game servers can be asked to show one warn. The second answer brings the warn the first one already
     * replaced, and it comes inside a callback that would swallow an exception.
     */
    @Test
    void toldASecondTimeDoesNothing() throws IOException {
        Warns warns = load("[]");
        Warn warn = warns.add("Steve", UUID, "spamming chat", MOD, 100);
        warns.told(warn);
        warns.told(warn);

        assertEquals(1, warns.of("Steve").size());
        assertTrue(warns.of("Steve").get(0).isTold());
    }

    @Test
    void toldDoesNothingForAWarnThatIsNotInTheList() throws IOException {
        Warns warns = load("[]");
        warns.add("Steve", UUID, "spamming chat", MOD, 100);
        // The same values, but not the object the list holds
        warns.told(new Warn("Steve", UUID, "spamming chat", MOD, 100, false));

        assertEquals(1, warns.of("Steve").size());
        assertFalse(warns.of("Steve").get(0).isTold());
    }

    private Warns load(String content) throws IOException {
        Path file = dir.resolve("warns.json");
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        Warns warns = new Warns(file);
        warns.load();
        return warns;
    }
}
