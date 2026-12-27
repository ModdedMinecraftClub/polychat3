package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WhitelistTest {
    private static final String ADMIN = "123456789012345678";

    @TempDir
    Path dir;

    @Test
    void missingFileMeansNobodyIsOnIt() throws IOException {
        Whitelist whitelist = new Whitelist(file());
        whitelist.load();
        assertEquals(Collections.emptyList(), whitelist.list());
        assertFalse(Files.exists(file()), "load must not create the file");
    }

    @Test
    void severalPlayersAreAddedAtOnce() throws IOException {
        Whitelist whitelist = load("[]");
        assertEquals(Arrays.asList("Steve", "Alex"), whitelist.add(Arrays.asList("Steve", "Alex"), ADMIN, 100));
        List<WhitelistEntry> list = whitelist.list();
        assertEquals(2, list.size());
        WhitelistEntry alex = list.get(0);
        assertEquals("Alex", alex.getName(), "sorted by name");
        assertEquals(ADMIN, alex.getBy());
        assertEquals(100, alex.getAt());
        assertFalse(alex.isRemoved());
    }

    @Test
    void aPlayerWhoIsOnItStaysAsTheyAre() throws IOException {
        Whitelist whitelist = load("[]");
        whitelist.add(Collections.singletonList("Steve"), ADMIN, 100);
        assertEquals(Collections.singletonList("Alex"), whitelist.add(Arrays.asList("STEVE", "Alex"), "console", 200));
        WhitelistEntry steve = whitelist.list().get(1);
        assertEquals("Steve", steve.getName());
        assertEquals(ADMIN, steve.getBy());
        assertEquals(100, steve.getAt());
    }

    @Test
    void aNameGivenTwiceIsAddedOnce() throws IOException {
        Whitelist whitelist = load("[]");
        assertEquals(Collections.singletonList("Steve"), whitelist.add(Arrays.asList("Steve", "steve"), ADMIN, 100));
        assertEquals(1, whitelist.list().size());
    }

    @Test
    void aRemovedPlayerIsPutBack() throws IOException {
        Whitelist whitelist = load("[{\"name\":\"Steve\",\"by\":\"console\",\"at\":1,\"removed\":true}]");
        assertEquals(Collections.singletonList("Steve"), whitelist.add(Collections.singletonList("Steve"), ADMIN, 100));
        WhitelistEntry steve = whitelist.list().get(0);
        assertFalse(steve.isRemoved());
        assertEquals(ADMIN, steve.getBy());
        assertEquals(100, steve.getAt());
    }

    @Test
    void aRemovedPlayerKeepsTheirEntry() throws IOException {
        Whitelist whitelist = load("[]");
        whitelist.add(Arrays.asList("Steve", "Alex"), ADMIN, 100);
        assertEquals(Collections.singletonList("Steve"), whitelist.remove(Arrays.asList("steve", "Zed"), "console", 200),
                "Zed was never on it");
        WhitelistEntry steve = whitelist.list().get(1);
        assertEquals("Steve", steve.getName(), "spelled as when added");
        assertTrue(steve.isRemoved(), "the entry stays so the removal is replayed");
        assertEquals("console", steve.getBy());
        assertEquals(200, steve.getAt());
        assertEquals(Collections.emptyList(), whitelist.remove(Collections.singletonList("Steve"), ADMIN, 300));
    }

    @Test
    void oneBadNameRemovesNobody() throws IOException {
        Whitelist whitelist = load("[]");
        whitelist.add(Collections.singletonList("Steve"), ADMIN, 100);
        assertThrows(IllegalArgumentException.class, () -> whitelist.remove(Arrays.asList("Steve", "@a"), ADMIN, 1));
        assertFalse(whitelist.list().get(0).isRemoved());
    }

    @Test
    void oneBadNameAddsNobody() throws IOException {
        Whitelist whitelist = load("[]");
        assertThrows(IllegalArgumentException.class, () -> whitelist.add(Arrays.asList("Steve", "not a name"), ADMIN, 1));
        assertThrows(IllegalArgumentException.class, () -> whitelist.add(Arrays.asList("Steve", null), ADMIN, 1));
        assertEquals(Collections.emptyList(), whitelist.list());
    }

    @Test
    void theListSurvivesARestart() throws IOException {
        load("[]").add(Arrays.asList("Steve", "Alex"), ADMIN, 100);
        Whitelist again = new Whitelist(file());
        again.load();
        assertEquals(2, again.list().size());
        assertEquals("Steve", again.list().get(1).getName());
    }

    @Test
    void addingNobodyNewDoesNotWriteTheFile() throws IOException {
        Whitelist whitelist = load("[{\"name\":\"Steve\",\"by\":\"console\",\"at\":1,\"removed\":false}]");
        Files.delete(file());
        assertEquals(Collections.emptyList(), whitelist.add(Collections.singletonList("Steve"), ADMIN, 100));
        assertFalse(Files.exists(file()));
    }

    @Test
    void aFileTheHubCannotUseIsRefused() {
        for (String json : Arrays.asList("", "{", "[null]", "[{\"by\":\"console\",\"at\":1}]",
                "[{\"name\":\"not a name\",\"by\":\"console\",\"at\":1}]", "[{\"name\":\"Steve\",\"at\":1}]")) {
            assertThrows(IOException.class, () -> load(json), json);
        }
    }

    private Path file() {
        return dir.resolve("whitelist.json");
    }

    private Whitelist load(String json) throws IOException {
        Files.write(file(), json.getBytes(StandardCharsets.UTF_8));
        Whitelist whitelist = new Whitelist(file());
        whitelist.load();
        return whitelist;
    }
}
