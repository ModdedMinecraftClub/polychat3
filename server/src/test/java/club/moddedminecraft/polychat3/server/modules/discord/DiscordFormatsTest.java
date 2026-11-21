package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

/** The exact lines the bot posts, and that text from the game can't turn into Discord formatting. */
class DiscordFormatsTest {

    @Test
    void chatHasTheTagThePlayerAndTheText() {
        assertEquals("`[A5]` Steve: hi", DiscordFormats.chat("a5", "Steve", "hi"));
    }

    @Test
    void theTagIsTheWholeIdInUpperCase() {
        assertEquals("`[ATM-9]` Steve: hi", DiscordFormats.chat("atm-9", "Steve", "hi"));
        assertEquals("`[GT_NH]` Steve: hi", DiscordFormats.chat("gt_nh", "Steve", "hi"));
    }

    @Test
    void joinedAndLeft() {
        assertEquals("`[A5]` Steve joined", DiscordFormats.joined("a5", "Steve"));
        assertEquals("`[A5]` Steve left", DiscordFormats.left("a5", "Steve"));
    }

    @Test
    void formattingInTheMessageIsEscaped() {
        assertEquals("`[A5]` Steve: \\*bold\\* and \\_italic\\_", DiscordFormats.chat("a5", "Steve", "*bold* and _italic_"));
        assertEquals("`[A5]` Steve: \\`code\\`", DiscordFormats.chat("a5", "Steve", "`code`"));
        // One backslash before the pair is enough to stop the strikethrough
        assertEquals("`[A5]` Steve: \\~~gone\\~~", DiscordFormats.chat("a5", "Steve", "~~gone~~"));
    }

    @Test
    void formattingInThePlayerNameIsEscaped() {
        assertEquals("`[A5]` \\_Steve\\_: hi", DiscordFormats.chat("a5", "_Steve_", "hi"));
        assertEquals("`[A5]` \\_Steve\\_ joined", DiscordFormats.joined("a5", "_Steve_"));
        assertEquals("`[A5]` \\_Steve\\_ left", DiscordFormats.left("a5", "_Steve_"));
    }

    @Test
    void statusSaysWhatHappenedForEveryState() {
        assertEquals("`[A5]` All the Mods 5 is starting", status(ServerState.STARTING));
        assertEquals("`[A5]` All the Mods 5 started", status(ServerState.STARTED));
        assertEquals("`[A5]` All the Mods 5 is stopping", status(ServerState.STOPPING));
        assertEquals("`[A5]` All the Mods 5 stopped", status(ServerState.STOPPED));
        assertEquals("`[A5]` All the Mods 5 crashed", status(ServerState.CRASHED));
        assertEquals("`[A5]` All the Mods 5 went offline", status(ServerState.OFFLINE));
        assertEquals("`[A5]` All the Mods 5 is not responding", status(ServerState.UNRESPONSIVE));
    }

    @Test
    void formattingInTheServerNameIsEscaped() {
        assertEquals("`[A5]` \\*New\\* pack started", DiscordFormats.status("a5", "*New* pack", ServerState.STARTED));
    }

    private static String status(ServerState state) {
        return DiscordFormats.status("a5", "All the Mods 5", state);
    }

    @Test
    void onlineWithNoServers() {
        assertEquals("No game server has connected yet.", DiscordFormats.online(Collections.emptyList()));
    }

    @Test
    void onlineListsEachServerOnItsOwnLine() {
        List<S2CServerEntry> servers = Arrays.asList(
                entry("a5", "All the Mods 5", "a5.example.com", 20, ServerState.STARTED, "Steve", "Alex"),
                entry("gt", "GregTech", "", 10, ServerState.STARTED),
                entry("sb", "Skyblock", "", 10, ServerState.OFFLINE));

        assertEquals("`[A5]` All the Mods 5: started, 2/20 players (Steve, Alex), a5.example.com\n"
                + "`[GT]` GregTech: started, 0/10 players\n"
                + "`[SB]` Skyblock: offline", DiscordFormats.online(servers));
    }

    @Test
    void onlineShowsAPlayerCountOnlyWhileTheServerRuns() {
        assertEquals("`[A5]` Pack: starting, 0/20 players", online(ServerState.STARTING));
        assertEquals("`[A5]` Pack: stopping, 0/20 players", online(ServerState.STOPPING));
        assertEquals("`[A5]` Pack: unresponsive, 0/20 players", online(ServerState.UNRESPONSIVE));
        assertEquals("`[A5]` Pack: stopped", online(ServerState.STOPPED));
        assertEquals("`[A5]` Pack: crashed", online(ServerState.CRASHED));
        assertEquals("`[A5]` Pack: offline", online(ServerState.OFFLINE));
    }

    @Test
    void onlineEscapesNamesFromTheGame() {
        List<S2CServerEntry> servers = Collections
                .singletonList(entry("a5", "*New* pack", "", 20, ServerState.STARTED, "_Steve_"));

        assertEquals("`[A5]` \\*New\\* pack: started, 1/20 players (\\_Steve\\_)", DiscordFormats.online(servers));
    }

    @Test
    void onlineNeverPassesDiscordsLimit() {
        List<S2CServerEntry> servers = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            servers.add(entry("s" + i, "A server with quite a long name " + i, "", 20, ServerState.STARTED, "Steve"));
        }

        String text = DiscordFormats.online(servers);

        assertEquals(DiscordFormats.MESSAGE_LIMIT, text.length());
        assertTrue(text.endsWith("…"));
    }

    private static String online(ServerState state) {
        return DiscordFormats.online(Collections.singletonList(entry("a5", "Pack", "", 20, state)));
    }

    private static S2CServerEntry entry(String id, String name, String address, int maxPlayers, ServerState state,
            String... players) {
        List<PlayerInfo> infos = new ArrayList<>();
        for (String player : players) {
            infos.add(new PlayerInfo(player, "ec561538-f3fd-461d-aff5-086b22154bce"));
        }
        return new S2CServerEntry(id, name, "white", address, maxPlayers, state, infos);
    }

    @Test
    void commandResultShowsTheOutputInACodeBlock() {
        assertEquals("`[A5]` tps:\n```\nOverall: 20.0 TPS\n```",
                DiscordFormats.commandResult("a5", "tps", true, "Overall: 20.0 TPS\n", false));
    }

    @Test
    void commandResultSaysWhenTheServerReportedAnError() {
        assertEquals("`[A5]` tps (error):\n```\nUnknown command\n```",
                DiscordFormats.commandResult("a5", "tps", false, "Unknown command", false));
    }

    @Test
    void commandResultWithNoOutput() {
        assertEquals("`[A5]` restart: no output", DiscordFormats.commandResult("a5", "restart", true, "", false));
        assertEquals("`[A5]` restart (error): no output",
                DiscordFormats.commandResult("a5", "restart", false, " \n", false));
    }

    @Test
    void commandResultMarksOutputTheServerCut() {
        assertEquals("`[A5]` tps:\n```\nhalf an ans\n```\nAnswer cut short",
                DiscordFormats.commandResult("a5", "tps", true, "half an ans", true));
    }

    @Test
    void commandResultCutsOutputThatIsTooLongForOneMessage() {
        StringBuilder longOutput = new StringBuilder();
        for (int i = 0; i < 300; i++) {
            longOutput.append("line ").append(i).append(" of a long answer\n");
        }

        String text = DiscordFormats.commandResult("a5", "exec", true, longOutput.toString(), false);

        assertEquals(DiscordFormats.MESSAGE_LIMIT, text.length());
        assertTrue(text.startsWith("`[A5]` exec:\n```\nline 0 of a long answer\n"));
        assertTrue(text.endsWith("\n```\nAnswer cut short"));
    }

    @Test
    void commandResultCannotCloseItsOwnCodeBlock() {
        assertEquals("`[A5]` exec:\n```\nbefore '''after\n```",
                DiscordFormats.commandResult("a5", "exec", true, "before ```after", false));
    }

    @Test
    void commandFailedGivesTheReason() {
        assertEquals("`[A5]` tps failed: a5 is not connected",
                DiscordFormats.commandFailed("a5", "tps", "a5 is not connected"));
        assertEquals("`[NOPE]` tps failed: no answer within 10 s",
                DiscordFormats.commandFailed("nope", "tps", "no answer within 10 s"));
    }

    @Test
    void plainTextIsLeftAlone() {
        assertEquals("`[A5]` Steve: 2 + 2 = 4, ok?", DiscordFormats.chat("a5", "Steve", "2 + 2 = 4, ok?"));
    }
}
