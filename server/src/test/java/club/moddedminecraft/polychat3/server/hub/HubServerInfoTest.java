package club.moddedminecraft.polychat3.server.hub;

import static club.moddedminecraft.polychat3.server.hub.RecordingServer.await;
import static club.moddedminecraft.polychat3.server.hub.RecordingServer.settle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SServerInfo;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

/**
 * The c2s serverInfo frame through a real hub thread, from a game server whose socket only records what the hub sends
 * it: a valid one shows in the server list, one that breaks PROTOCOL.md's rules is acknowledged and not kept.
 */
class HubServerInfoTest {
    @TempDir
    Path dir;

    private final RecordingServer server = new RecordingServer();

    private Hub hub() throws Exception {
        return new Hub("token", dir.resolve("mutes.json"), dir.resolve("bans.json"), dir.resolve("warns.json"),
                dir.resolve("whitelist.json"), 10);
    }

    /** @return the hub's entry for the one game server. */
    private static S2CServerEntry entry(Hub hub) throws Exception {
        settle(hub);
        return await(hub.serverList()).get(0);
    }

    @Test
    void aServerInfoShowsInTheServerList() throws Exception {
        Hub hub = hub();
        server.connect(hub, "starting");
        assertEquals("", entry(hub).getLoader());
        assertEquals("", entry(hub).getMinecraft());

        server.send(hub, new C2SServerInfo(1, "neoforge", "1.21"));
        assertEquals("neoforge", entry(hub).getLoader());
        assertEquals("1.21", entry(hub).getMinecraft());
        assertTrue(server.sentOne("acknowledgement"));
    }

    @Test
    void aServerInfoThatBreaksTheRulesIsAcknowledgedAndNotKept() throws Exception {
        String[][] bad = {
                { "Forge", "1.12" },
                { "", "1.12" },
                { "forge2", "1.12" },
                { "abcdefghijklmnopq", "1.12" },
                { "forge", "" },
                { "forge", "1.12 beta" },
                { "forge", "**1.12**" },
                { "forge", ".1" },
                { "forge", "1.12\n# big" },
                { "forge", "12345678901234567" },
        };
        Hub hub = hub();
        server.connect(hub, "starting");
        long seq = 0;
        for (String[] info : bad) {
            server.send(hub, new C2SServerInfo(++seq, info[0], info[1]));
            assertEquals("", entry(hub).getLoader(), info[0] + " " + info[1]);
            assertEquals("", entry(hub).getMinecraft(), info[0] + " " + info[1]);
        }
        assertTrue(server.sentOne("acknowledgement"), "still acknowledged, so the client's seq moves on");
    }

    @Test
    void aBadServerInfoLeavesTheLastGoodOne() throws Exception {
        Hub hub = hub();
        server.connect(hub, "starting");
        server.send(hub, new C2SServerInfo(1, "forge", "1.7.10"));
        server.send(hub, new C2SServerInfo(2, "forge", "<@everyone>"));
        assertEquals("forge", entry(hub).getLoader());
        assertEquals("1.7.10", entry(hub).getMinecraft());
    }
}
