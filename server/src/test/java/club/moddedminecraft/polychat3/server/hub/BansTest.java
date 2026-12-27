package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BansTest {
    private static final String UUID = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
    private static final String MOD = "123456789012345678";

    @TempDir
    Path dir;

    @Test
    void missingFileMeansNobodyWasBanned() throws IOException {
        Bans bans = new Bans(dir.resolve("bans.json"));
        bans.load();
        assertEquals(Collections.emptyList(), bans.list());
        assertFalse(Files.exists(dir.resolve("bans.json")), "load must not create the file");
    }

    @Test
    void aBanKeepsEverythingItWasGiven() throws IOException {
        Bans bans = load("[]");
        assertTrue(bans.ban("Steve", UUID, "griefing spawn", MOD, 1764800000L, null));
        Ban ban = only(bans);
        assertEquals("Steve", ban.getName());
        assertEquals(UUID, ban.getUuid());
        assertEquals("griefing spawn", ban.getReason());
        assertEquals(MOD, ban.getBy());
        assertEquals(1764800000L, ban.getAt());
        assertFalse(ban.isPardoned());
    }

    @Test
    void banningABannedPlayerChangesNothing() throws IOException {
        Bans bans = load("[]");
        assertTrue(bans.ban("Steve", UUID, "griefing spawn", MOD, 100, null));
        assertFalse(bans.ban("Steve", UUID, "another reason", "console", 200, null), "already banned");
        assertFalse(bans.ban("STEVE", null, "another reason", "console", 200, null), "same player in capitals");
        Ban ban = only(bans);
        assertEquals("griefing spawn", ban.getReason());
        assertEquals(MOD, ban.getBy());
        assertEquals(100, ban.getAt());
    }

    @Test
    void aBanThatHasRunOutIsExpired() throws IOException {
        Bans bans = load("[]");
        bans.ban("Steve", null, "griefing", MOD, 100, 200L);
        bans.ban("Alex", null, "spam", MOD, 100, 150L);
        assertEquals(Collections.emptyList(), bans.expired(149));
        assertEquals(Collections.singletonList("Alex"), bans.expired(150), "it ends at that second");
        assertEquals(Arrays.asList("Alex", "Steve"), bans.expired(1000));
    }

    @Test
    void aBanWithNoEndNeverExpires() throws IOException {
        Bans bans = load("[{\"name\":\"Old\",\"reason\":\"x\",\"by\":\"console\",\"at\":1,\"pardoned\":false}]");
        bans.ban("Steve", null, "griefing", MOD, 100, null);
        assertNull(bans.list().get(0).getExpires(), "a file from before bans could end");
        assertEquals(Collections.emptyList(), bans.expired(Long.MAX_VALUE));
    }

    @Test
    void aPardonedPlayerIsNotExpired() throws IOException {
        Bans bans = load("[]");
        bans.ban("Steve", null, "griefing", MOD, 100, 200L);
        bans.pardon("Steve");
        assertEquals(Collections.emptyList(), bans.expired(1000));
    }

    @Test
    void theEndSurvivesARestart() throws IOException {
        load("[]").ban("Steve", null, "griefing", MOD, 100, 200L);
        Bans again = new Bans(dir.resolve("bans.json"));
        again.load();
        assertEquals(200L, again.list().get(0).getExpires());
    }

    @Test
    void aPardonKeepsTheEntryAndMarksIt() throws IOException {
        Bans bans = load("[]");
        bans.ban("Steve", UUID, "griefing spawn", MOD, 100, null);
        assertTrue(bans.pardon("steve"));
        Ban ban = only(bans);
        assertTrue(ban.isPardoned(), "the entry stays so the pardon is replayed");
        assertEquals("Steve", ban.getName());
        assertEquals(UUID, ban.getUuid());
        assertEquals("griefing spawn", ban.getReason());
        assertEquals(MOD, ban.getBy());
        assertEquals(100, ban.getAt());
    }

    @Test
    void pardonReturnsTrueOnlyWhenTheListChanges() throws IOException {
        Bans bans = load("[]");
        assertFalse(bans.pardon("Steve"), "never banned");
        bans.ban("Steve", UUID, "griefing spawn", MOD, 100, null);
        assertTrue(bans.pardon("Steve"));
        assertFalse(bans.pardon("Steve"), "already pardoned");
    }

    @Test
    void aPardonedPlayerCanBeBannedAgainWithANewReason() throws IOException {
        Bans bans = load("[]");
        bans.ban("Steve", UUID, "griefing spawn", MOD, 100, null);
        bans.pardon("Steve");
        assertTrue(bans.ban("steve", null, "did it again", "console", 300, null));
        Ban ban = only(bans);
        assertFalse(ban.isPardoned());
        assertEquals("steve", ban.getName());
        assertNull(ban.getUuid());
        assertEquals("did it again", ban.getReason());
        assertEquals("console", ban.getBy());
        assertEquals(300, ban.getAt());
    }

    @Test
    void changesAreSavedAndLoadAgain() throws IOException {
        Path file = dir.resolve("bans.json");
        Bans bans = new Bans(file);
        bans.load();
        bans.ban("Steve", UUID, "griefing spawn", MOD, 100, null);
        bans.ban("alex_99", null, "x-ray", "console", 200, null);
        bans.pardon("Steve");

        Bans reloaded = new Bans(file);
        reloaded.load();
        assertEquals(Arrays.asList("alex_99", "Steve"), names(reloaded));
        Ban alex = reloaded.list().get(0);
        assertNull(alex.getUuid(), "an unknown UUID stays unknown");
        assertEquals("x-ray", alex.getReason());
        assertEquals("console", alex.getBy());
        assertEquals(200, alex.getAt());
        assertFalse(alex.isPardoned());
        Ban steve = reloaded.list().get(1);
        assertEquals(UUID, steve.getUuid());
        assertTrue(steve.isPardoned());
        assertFalse(Files.exists(dir.resolve("bans.json.tmp")), "the temp file is moved, not left behind");
    }

    @Test
    void aBanThatChangesNothingIsNotSaved() throws IOException {
        Path file = dir.resolve("bans.json");
        Bans bans = new Bans(file);
        assertFalse(bans.pardon("Steve"));
        assertFalse(Files.exists(file));
    }

    @Test
    void listIsSortedByNameWhateverItsCase() throws IOException {
        Bans bans = load("[]");
        bans.ban("steve", null, "a", MOD, 1, null);
        bans.ban("Alex", null, "b", MOD, 2, null);
        bans.ban("Zed", null, "c", MOD, 3, null);
        assertEquals(Arrays.asList("Alex", "steve", "Zed"), names(bans));
    }

    @Test
    void listIsACopy() throws IOException {
        Bans bans = load("[]");
        bans.ban("Steve", null, "a", MOD, 1, null);
        bans.list().clear();
        assertEquals(1, bans.list().size());
    }

    @Test
    void loadRefusesBrokenFiles() throws IOException {
        // Each would otherwise start the hub with an empty or wrong list, and the next save would keep it
        String entry = "{\"name\":\"Steve\",\"reason\":\"griefing\",\"by\":\"console\",\"at\":1,\"pardoned\":false}";
        for (String content : new String[] {"", "   ", "{", "{\"bans\": []}", "42", "[null]", "[\"Steve\"]",
                entry, "[" + entry + "] junk",
                "[{\"reason\":\"griefing\",\"by\":\"console\"}]",
                "[{\"name\":\"@a\",\"reason\":\"griefing\",\"by\":\"console\"}]",
                "[{\"name\":\"Steve Alex\",\"reason\":\"griefing\",\"by\":\"console\"}]",
                "[{\"name\":\"Steve\",\"by\":\"console\"}]",
                "[{\"name\":\"Steve\",\"reason\":\"\",\"by\":\"console\"}]",
                "[{\"name\":\"Steve\",\"reason\":\"with @e\",\"by\":\"console\"}]",
                "[{\"name\":\"Steve\",\"reason\":\"griefing\"}]"}) {
            Path file = write(content);
            assertThrows(IOException.class, () -> new Bans(file).load(), "content: " + content);
        }
    }

    @Test
    void loadsAFileWrittenByHand() throws IOException {
        Bans bans = load("[{\"name\":\"Steve\",\"reason\":\"griefing\",\"by\":\"console\",\"at\":5,\"pardoned\":true}]");
        Ban ban = only(bans);
        assertEquals("Steve", ban.getName());
        assertNull(ban.getUuid());
        assertTrue(ban.isPardoned());
        assertFalse(bans.pardon("Steve"), "already pardoned in the file");
    }

    @Test
    void entryFindsAPlayerWhateverTheCase() throws IOException {
        Bans bans = load("[]");
        assertNull(bans.entry("Steve"));
        bans.ban("Steve", UUID, "griefing spawn", MOD, 100, null);
        assertEquals("Steve", bans.entry("STEVE").getName());
        bans.pardon("Steve");
        assertTrue(bans.entry("steve").isPardoned(), "a pardoned entry is still an entry");
    }

    @Test
    void checkLetsAValidBanAndUnbanThrough() {
        Bans.check("Steve", true, "griefing spawn");
        Bans.check("Steve", false, "");
        Bans.check("Steve", false, "appeal accepted");
    }

    @Test
    void checkRefusesWhatIsNotAPlayerName() {
        for (String name : new String[] {null, "", "@a", "@e[type=player]", "Steve Alex", "Steve\nop Alex",
                "ec561538-f3fd-461d-aff5-086b22154bce", "aaaaaaaaaaaaaaaaa"}) {
            assertThrows(IllegalArgumentException.class, () -> Bans.check(name, true, "griefing"), "ban " + name);
            assertThrows(IllegalArgumentException.class, () -> Bans.check(name, false, ""), "unban " + name);
        }
    }

    @Test
    void checkRefusesABanWithoutAValidReason() {
        for (String reason : new String[] {null, "", " ", "with @e", "two\nlines", " leading space"}) {
            assertThrows(IllegalArgumentException.class, () -> Bans.check("Steve", true, reason), "reason " + reason);
        }
    }

    @Test
    void checkRefusesAnUnbanWithAReasonThatIsNotOne() {
        for (String reason : new String[] {null, " ", "with @e", "two\nlines"}) {
            assertThrows(IllegalArgumentException.class, () -> Bans.check("Steve", false, reason),
                    "reason " + reason);
        }
    }

    @Test
    void checkNeverRepeatsWhatItWasGiven() {
        IllegalArgumentException name = assertThrows(IllegalArgumentException.class,
                () -> Bans.check("@a-marker", true, "griefing"));
        assertFalse(name.getMessage().contains("marker"));
        IllegalArgumentException reason = assertThrows(IllegalArgumentException.class,
                () -> Bans.check("Steve", true, "@e-marker"));
        assertFalse(reason.getMessage().contains("marker"));
    }

    @Test
    void banRefusesWhatLoadWouldRefuseAndKeepsTheListAsItWas() throws IOException {
        Path file = dir.resolve("bans.json");
        Bans bans = new Bans(file);
        assertThrows(IllegalArgumentException.class, () -> bans.ban("@a", null, "griefing", MOD, 1, null));
        assertThrows(IllegalArgumentException.class, () -> bans.ban("Steve", null, "with @e", MOD, 1, null));
        assertThrows(IllegalArgumentException.class, () -> bans.ban("Steve", null, "", MOD, 1, null));
        assertThrows(IllegalArgumentException.class, () -> bans.ban("Steve", null, "griefing", null, 1, null));
        assertEquals(Collections.emptyList(), bans.list());
        assertFalse(Files.exists(file), "nothing was saved");
    }

    private Bans load(String content) throws IOException {
        Bans bans = new Bans(write(content));
        bans.load();
        return bans;
    }

    private Path write(String content) throws IOException {
        Path file = dir.resolve("bans.json");
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static Ban only(Bans bans) {
        assertEquals(1, bans.list().size());
        return bans.list().get(0);
    }

    private static List<String> names(Bans bans) {
        List<String> names = new ArrayList<>();
        for (Ban ban : bans.list()) {
            names.add(ban.getName());
        }
        return names;
    }
}
