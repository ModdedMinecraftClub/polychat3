package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.server.module.ReloadResult;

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
        return new S2CServerEntry(id, name, "white", address, maxPlayers, "", "", state, infos);
    }

    @Test
    void commandMessagesIsOneMessageWhenTheOutputFits() {
        assertEquals(Collections.singletonList("`[A5]` tps:\n```\nOverall: 20.0 TPS\n```"),
                DiscordFormats.commandMessages("a5", "tps", true, "Overall: 20.0 TPS\n", false));
        assertEquals(Collections.singletonList("`[A5]` tps (error):\n```\nUnknown command\n```"),
                DiscordFormats.commandMessages("a5", "tps", false, "Unknown command", false));
    }

    @Test
    void commandMessagesWithNoOutput() {
        assertEquals(Collections.singletonList("`[A5]` restart: no output"),
                DiscordFormats.commandMessages("a5", "restart", true, "", false));
        assertEquals(Collections.singletonList("`[A5]` restart (error): no output"),
                DiscordFormats.commandMessages("a5", "restart", false, " \n", false));
    }

    @Test
    void commandMessagesMarksOutputTheServerCut() {
        assertEquals(Collections.singletonList("`[A5]` tps:\n```\nhalf an ans\n```\nAnswer cut short"),
                DiscordFormats.commandMessages("a5", "tps", true, "half an ans", true));
    }

    @Test
    void commandMessagesCannotCloseItsOwnCodeBlock() {
        assertEquals(Collections.singletonList("`[A5]` exec:\n```\nbefore '''after\n```"),
                DiscordFormats.commandMessages("a5", "exec", true, "before ```after", false));
    }

    @Test
    void commandMessagesSpreadsLongOutputOverSeveralMessages() {
        List<String> messages = DiscordFormats.commandMessages("a5", "exec", true, lines(200), false);

        assertEquals(3, messages.size());
        assertTrue(messages.get(0).startsWith("`[A5]` exec:\n```\nline 0 of a long answer\n"));
        StringBuilder shown = new StringBuilder();
        for (int i = 0; i < messages.size(); i++) {
            String message = messages.get(i);
            assertTrue(message.length() <= DiscordFormats.MESSAGE_LIMIT, message.length() + " characters");
            // Every message is a whole code block of whole lines, and only the first has the header
            String block = i == 0 ? message.substring("`[A5]` exec:\n".length()) : message;
            assertTrue(block.startsWith("```\nline "), block);
            assertTrue(block.endsWith(" of a long answer\n```"), block);
            shown.append(block, "```\n".length(), block.length() - "```".length());
        }
        assertEquals(lines(200), shown.toString());
    }

    @Test
    void commandMessagesMarksOnlyTheLastMessageWhenTheServerCutLongOutput() {
        List<String> messages = DiscordFormats.commandMessages("a5", "exec", true, lines(200), true);

        assertEquals(3, messages.size());
        assertFalse(messages.get(0).contains("Answer cut short"));
        assertFalse(messages.get(1).contains("Answer cut short"));
        assertTrue(messages.get(2).endsWith("\n```\nAnswer cut short"));
    }

    @Test
    void commandMessagesStopsAtTheMostMessagesAndSaysSo() {
        List<String> messages = DiscordFormats.commandMessages("a5", "exec", true, lines(2000), false);

        assertEquals(DiscordFormats.MAX_MESSAGES, messages.size());
        for (String message : messages) {
            assertTrue(message.length() <= DiscordFormats.MESSAGE_LIMIT, message.length() + " characters");
        }
        assertTrue(messages.get(DiscordFormats.MAX_MESSAGES - 1).endsWith(" of a long answer\n```\nAnswer cut short"));
    }

    @Test
    void commandMessagesFitEvenWhenOneLineIsLongerThanAMessage() {
        StringBuilder oneLine = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            oneLine.append('x');
        }
        List<String> messages = DiscordFormats.commandMessages("a-very-long-id16", "exec", false,
                oneLine.toString(), true);

        assertEquals(3, messages.size());
        for (String message : messages) {
            assertTrue(message.length() <= DiscordFormats.MESSAGE_LIMIT, message.length() + " characters");
        }
    }

    /** That many numbered lines, each ending with a line break. */
    private static String lines(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < count; i++) {
            text.append("line ").append(i).append(" of a long answer\n");
        }
        return text.toString();
    }

    @Test
    void commandFailedGivesTheReason() {
        assertEquals("`[A5]` tps failed: a5 is not connected",
                DiscordFormats.commandFailed("a5", "tps", "a5 is not connected"));
        assertEquals("`[NOPE]` tps failed: no answer within 10 s",
                DiscordFormats.commandFailed("nope", "tps", "no answer within 10 s"));
    }

    private static final String RELOAD_FIRST_LINE = "Config files read again. The info message, if there is one, "
            + "follows at its next refresh.";

    @Test
    void reloadResultsNameEveryModuleInOrder() {
        assertEquals(RELOAD_FIRST_LINE + "\n`discord`: reloaded\n`restarts`: reloaded",
                DiscordFormats.reloadResults(Arrays.asList(ReloadResult.ok("discord", Collections.emptyList()),
                        ReloadResult.ok("restarts", Collections.emptyList()))));
    }

    @Test
    void reloadResultsNameEverySettingThatNeedsARestart() {
        assertEquals(
                RELOAD_FIRST_LINE + "\n`discord`: reloaded. Changed, but only used after a restart of the hub: "
                        + "`bot_token`, `chat_channel_id`",
                DiscordFormats.reloadResults(Arrays.asList(
                        ReloadResult.ok("discord", Arrays.asList("bot_token", "chat_channel_id")))));
    }

    /** A refused file is named with its reason as plain text, and the modules after it are still listed. */
    @Test
    void reloadResultsSayWhyAModuleKeptItsOldSettings() {
        assertEquals(
                RELOAD_FIRST_LINE
                        + "\n`broadcasts`: not reloaded, the old settings stay in use: has \\*\\*bold\\*\\*"
                        + "\n`restarts`: reloaded",
                DiscordFormats.reloadResults(Arrays.asList(ReloadResult.failed("broadcasts", "has **bold**"),
                        ReloadResult.ok("restarts", Collections.emptyList()))));
    }

    @Test
    void reloadResultsWithoutAReasonSaySo() {
        assertEquals(
                RELOAD_FIRST_LINE + "\n`broadcasts`: not reloaded, the old settings stay in use: no reason given",
                DiscordFormats.reloadResults(Arrays.asList(ReloadResult.failed("broadcasts", null))));
    }

    /** Three refused files with long reasons are more than one message holds, so the reply is cut. */
    @Test
    void reloadResultsFitOneMessage() {
        StringBuilder reason = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            reason.append('x');
        }
        String reply = DiscordFormats.reloadResults(Arrays.asList(ReloadResult.failed("a", reason.toString()),
                ReloadResult.failed("b", reason.toString()), ReloadResult.failed("c", reason.toString())));
        assertEquals(DiscordFormats.MESSAGE_LIMIT, reply.length());
        assertTrue(reply.endsWith("…"), reply.substring(reply.length() - 20));
    }

    @Test
    void plainTextIsLeftAlone() {
        assertEquals("`[A5]` Steve: 2 + 2 = 4, ok?", DiscordFormats.chat("a5", "Steve", "2 + 2 = 4, ok?"));
    }

    private static final String STEVE_UUID = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
    private static final String OTHER_UUID = "00000000-0000-0000-0000-000000000001";

    @Test
    void aMuteByNameShowsTheNameAndTheUuid() {
        assertEquals("Muted Steve (`" + STEVE_UUID + "`). Once they are offline, /unmute needs that UUID.",
                DiscordFormats.muteDone("Steve", STEVE_UUID, true, null, true));
        assertEquals("Muted Steve (`" + STEVE_UUID + "`) until <t:1700000000:f>. Once they are offline, /unmute needs"
                + " that UUID.", DiscordFormats.muteDone("Steve", STEVE_UUID, true, 1700000000L, true));
        assertEquals("Unmuted Steve (`" + STEVE_UUID + "`).",
                DiscordFormats.muteDone("Steve", STEVE_UUID, false, null, true));
    }

    @Test
    void aMuteByUuidShowsTheUuidOnceInLowerCase() {
        assertEquals("Muted `" + STEVE_UUID + "`. Once they are offline, /unmute needs that UUID.",
                DiscordFormats.muteDone(STEVE_UUID.toUpperCase(Locale.ROOT), STEVE_UUID, true, null, true));
        assertEquals("Unmuted `" + STEVE_UUID + "`.",
                DiscordFormats.muteDone(STEVE_UUID, STEVE_UUID.toUpperCase(Locale.ROOT), false, null, true));
    }

    @Test
    void aMuteThatChangedNothingSaysSo() {
        assertEquals("Steve (`" + STEVE_UUID + "`) was already muted.",
                DiscordFormats.muteDone("Steve", STEVE_UUID, true, null, false));
        assertEquals("Steve (`" + STEVE_UUID + "`) was not muted.",
                DiscordFormats.muteDone("Steve", STEVE_UUID, false, null, false));
        assertEquals("`" + STEVE_UUID + "` was not muted.",
                DiscordFormats.muteDone(STEVE_UUID, STEVE_UUID, false, null, false));
    }

    @Test
    void aMuteThatFoundNobodySaysHowToNameSomeoneOffline() {
        assertEquals("No player called Steve is online. A player who is offline can only be muted or unmuted by "
                + "their UUID.", DiscordFormats.muteFailed("Steve"));
    }

    @Test
    void aNameSharedByTwoPlayersListsBothUuids() {
        assertEquals("2 players called Steve are online. Use the UUID of the one you mean: " + STEVE_UUID + ", "
                + OTHER_UUID, DiscordFormats.muteAmbiguous("Steve", Arrays.asList(STEVE_UUID, OTHER_UUID)));
    }

    @Test
    void aNameSharedByManyListsOnlyTheFirstUuids() {
        List<String> uuids = new ArrayList<>();
        for (int i = 0; i < DiscordFormats.MAX_UUIDS + 3; i++) {
            uuids.add("00000000-0000-0000-0000-00000000000" + i);
        }
        String reply = DiscordFormats.muteAmbiguous("Steve", uuids);
        assertTrue(reply.startsWith("8 players called Steve are online."), reply);
        assertTrue(reply.contains("00000000-0000-0000-0000-000000000004"), reply);
        assertFalse(reply.contains("00000000-0000-0000-0000-000000000005"), reply);
        assertTrue(reply.endsWith(" and 3 more"), reply);
    }

    @Test
    void whatWasTypedForAPlayerIsEscapedAndCutInEveryMuteReply() {
        StringBuilder typed = new StringBuilder("**x**");
        for (int i = 0; i < 6000; i++) {
            typed.append('_');
        }
        List<String> replies = Arrays.asList(
                DiscordFormats.muteDone(typed.toString(), STEVE_UUID, true, null, true),
                DiscordFormats.muteFailed(typed.toString()),
                DiscordFormats.muteAmbiguous(typed.toString(), Arrays.asList(typed.toString(), "`@everyone`")));
        for (String reply : replies) {
            assertTrue(reply.contains("\\*\\*x\\*\\*"), reply);
            assertTrue(reply.length() <= 400, "length " + reply.length());
        }
        // A UUID nobody has checked can't open or close a code span
        assertTrue(replies.get(2).contains("\\`@everyone\\`"), replies.get(2));
    }

    @Test
    void notAServerSaysWhereToFindAnId() {
        // It takes nothing that was typed, so it can't grow past one message
        assertEquals("That is not a server id. Use an id that /online shows, for example a5.",
                DiscordFormats.notAServer());
    }

    @Test
    void fitLeavesTextThatFitsAlone() {
        assertEquals("", DiscordFormats.fit("", 5));
        assertEquals("hi", DiscordFormats.fit("hi", 5));
        // Exactly the limit still fits
        assertEquals("hello", DiscordFormats.fit("hello", 5));
    }

    @Test
    void fitCutsLongerTextToTheLimitAndMarksTheCut() {
        assertEquals("hell…", DiscordFormats.fit("hello!", 5));
        assertEquals("hell…", DiscordFormats.fit("hello, and a lot more after it", 5));
    }

    @Test
    void fitKeepsAChatLineInsideOneMessage() {
        StringBuilder message = new StringBuilder();
        for (int i = 0; i < 3000; i++) {
            // Escaping doubles each of these, so the line is far past the limit
            message.append('*');
        }

        String line = DiscordFormats.fit(DiscordFormats.chat("a5", "Steve", message.toString()),
                DiscordFormats.MESSAGE_LIMIT);

        assertEquals(DiscordFormats.MESSAGE_LIMIT, line.length());
        assertTrue(line.startsWith("`[A5]` Steve: \\*"), line.substring(0, 20));
        assertTrue(line.endsWith("…"));
    }
}
