package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SChatMessage;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CChatMessage;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

/** Chat a module sends: its fields, its place in the relay numbering, and its replay. */
class RelayTest {
    private static final String STEVE = "ec561538-f3fd-461d-aff5-086b22154bce";

    private final Relay relay = new Relay();

    @Test
    void moduleChatCarriesWhatItWasGiven() {
        S2CRelayed frame = relay.chat("discord", "Discord", "Heather", "123456789012345678", "hi from Discord");

        S2CChatMessage chat = assertInstanceOf(S2CChatMessage.class, frame);
        assertEquals("discord", chat.getServer());
        assertEquals("Discord", chat.getServerName());
        assertEquals("Heather", chat.getPlayer());
        assertEquals("123456789012345678", chat.getSenderId());
        assertEquals("hi from Discord", chat.getMessage());
    }

    @Test
    void moduleChatSharesTheRelayNumbering() {
        assertEquals(1, gameChat("a5", "one").getSeq());
        assertEquals(2, relay.chat("discord", "Discord", "Heather", "123456789012345678", "two").getSeq());
        assertEquals(3, gameChat("a5", "three").getSeq());
    }

    @Test
    void moduleChatIsReplayedToAGameServer() {
        S2CRelayed fromGame = gameChat("a5", "one");
        S2CRelayed fromModule = relay.chat("discord", "Discord", "Heather", "123456789012345678", "two");

        // a5 never gets its own chat back, but does get the module's
        assertEquals(Collections.singletonList(fromModule), relay.missed("a5", 0));
        List<S2CRelayed> forAnother = relay.missed("b2", 0);
        assertEquals(2, forAnother.size());
        assertEquals(fromGame, forAnother.get(0));
        assertEquals(fromModule, forAnother.get(1));
        // Nothing newer than the client's lastRelayed
        assertEquals(Collections.emptyList(), relay.missed("b2", fromModule.getSeq()));
    }

    /** Chat from Steve on a game server, relayed as the hub does it. */
    private S2CRelayed gameChat(String server, String message) {
        S2CServerEntry origin = new S2CServerEntry(server, "Server " + server, "white", "", 20, "", "",
                ServerState.STARTED, Collections.<PlayerInfo>emptyList());
        return relay.relayed(origin, new C2SChatMessage(1, "Steve", STEVE, message));
    }
}
