package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

/** Which players a typed name or UUID stands for. */
class PlayersTest {
    private static final String STEVE_UUID = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
    private static final String ALEX_UUID = "61699b2e-d327-4a01-9f1e-0ea8c3f06bc6";
    private static final String OTHER_STEVE_UUID = "00000000-0000-0000-0000-000000000001";

    private static final PlayerInfo STEVE = new PlayerInfo("Steve", STEVE_UUID);
    private static final PlayerInfo ALEX = new PlayerInfo("Alex", ALEX_UUID);
    private static final PlayerInfo OTHER_STEVE = new PlayerInfo("Steve", OTHER_STEVE_UUID);

    private static S2CServerEntry server(String id, PlayerInfo... players) {
        return new S2CServerEntry(id, "Name of " + id, "yellow", id + ".example.com", 40, "", "",
                ServerState.STARTED, Arrays.asList(players));
    }

    @Test
    void aNameGivesThatPlayersUuid() {
        List<S2CServerEntry> servers = Collections.singletonList(server("a5", STEVE, ALEX));

        assertEquals(Collections.singletonList(STEVE_UUID), Players.uuidsNamed(servers, "Steve"));
        assertEquals(Collections.singletonList(ALEX_UUID), Players.uuidsNamed(servers, "Alex"));
    }

    @Test
    void upperAndLowerCaseDoNotMatter() {
        List<S2CServerEntry> servers = Collections.singletonList(server("a5", STEVE, ALEX));

        assertEquals(Collections.singletonList(STEVE_UUID), Players.uuidsNamed(servers, "steve"));
        assertEquals(Collections.singletonList(STEVE_UUID), Players.uuidsNamed(servers, "STEVE"));
    }

    @Test
    void aPlayerOnAnyServerIsFound() {
        List<S2CServerEntry> servers = Arrays.asList(server("a5", ALEX), server("b2"), server("c1", STEVE));

        assertEquals(Collections.singletonList(STEVE_UUID), Players.uuidsNamed(servers, "Steve"));
    }

    @Test
    void aNameNobodyOnlineHasGivesNothing() {
        List<S2CServerEntry> servers = Arrays.asList(server("a5", ALEX), server("b2"));

        assertEquals(Collections.emptyList(), Players.uuidsNamed(servers, "Steve"));
        // Only a whole name counts
        assertEquals(Collections.emptyList(), Players.uuidsNamed(servers, "Al"));
        assertEquals(Collections.emptyList(), Players.uuidsNamed(servers, "Alexa"));
    }

    @Test
    void noServersGiveNothing() {
        assertEquals(Collections.emptyList(), Players.uuidsNamed(Collections.emptyList(), "Steve"));
    }

    @Test
    void onePlayerOnTwoServersIsOneUuid() {
        List<S2CServerEntry> servers = Arrays.asList(server("a5", STEVE), server("b2", ALEX, STEVE));

        assertEquals(Collections.singletonList(STEVE_UUID), Players.uuidsNamed(servers, "Steve"));
    }

    @Test
    void twoPlayersSharingANameGiveBothUuids() {
        List<S2CServerEntry> servers = Arrays.asList(server("a5", STEVE), server("b2", OTHER_STEVE));

        assertEquals(Arrays.asList(STEVE_UUID, OTHER_STEVE_UUID), Players.uuidsNamed(servers, "Steve"));
    }

    @Test
    void aUuidIsNeverMatchedAsAName() {
        List<S2CServerEntry> servers = Collections.singletonList(server("a5", STEVE));

        assertEquals(Collections.emptyList(), Players.uuidsNamed(servers, STEVE_UUID));
    }

    @Test
    void aUuidGivesThatPlayersNameAsTheGameSpellsIt() {
        List<S2CServerEntry> servers = Arrays.asList(server("a5", ALEX), server("b2"), server("c1", STEVE));

        assertEquals("Steve", Players.nameOf(servers, STEVE_UUID));
        assertEquals("Alex", Players.nameOf(servers, ALEX_UUID.toUpperCase(Locale.ROOT)));
    }

    @Test
    void aUuidNobodyOnlineHasGivesNoName() {
        List<S2CServerEntry> servers = Arrays.asList(server("a5", ALEX), server("b2"));

        assertNull(Players.nameOf(servers, STEVE_UUID));
        assertNull(Players.nameOf(servers, "Alex"));
        assertNull(Players.nameOf(Collections.emptyList(), ALEX_UUID));
    }
}
