package club.moddedminecraft.polychat3.server.hub;

import static club.moddedminecraft.polychat3.server.hub.RecordingServer.await;
import static club.moddedminecraft.polychat3.server.hub.RecordingServer.settle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import club.moddedminecraft.polychat3.core.payloads.PayloadCodec;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SBan;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SServerStatus;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;
import club.moddedminecraft.polychat3.server.net.Connection;

/**
 * Bans through a real hub thread, with a ban file in a temp folder: Hub.ban, pardon and bans as a module calls them
 * with no game server connected, then the c2s ban frame from a game server whose socket only records what the hub
 * sends it, then the replay of the whole list on a server that reports started.
 */
class HubBanTest {
    @TempDir
    Path dir;

    private final RecordingServer server = new RecordingServer();

    private Hub hub() throws Exception {
        return new Hub("token", dir.resolve("mutes.json"), dir.resolve("bans.json"), dir.resolve("warns.json"),
                dir.resolve("whitelist.json"), 10);
    }

    @Test
    void aBanGoesOnTheList() throws Exception {
        Hub hub = hub();
        BanResult result = await(hub.ban("Steve", "griefing", null, "1234"));
        assertTrue(result.isChanged());
        assertTrue(result.getAnswers().isEmpty());

        List<Ban> list = await(hub.bans());
        assertEquals(1, list.size());
        Ban ban = list.get(0);
        assertEquals("Steve", ban.getName());
        assertNull(ban.getUuid());
        assertEquals("griefing", ban.getReason());
        assertEquals("1234", ban.getBy());
        assertFalse(ban.isPardoned());
    }

    @Test
    void aSecondBanChangesNothing() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        BanResult second = await(hub.ban("Steve", "again", null, "5678"));
        assertFalse(second.isChanged());
        assertEquals("griefing", await(hub.bans()).get(0).getReason());
    }

    /** The game would take {@code @a} as everyone online, so it must never reach the list or a console. */
    @Test
    void aNameThatIsNotAPlayerNameIsRefused() throws Exception {
        Hub hub = hub();
        CompletableFuture<BanResult> refused = hub.ban("@a", "griefing", null, "1234");
        ExecutionException e = assertThrows(ExecutionException.class, () -> await(refused));
        assertEquals(IllegalArgumentException.class, e.getCause().getClass());
        assertTrue(await(hub.bans()).isEmpty());
    }

    @Test
    void aReasonThatIsNotAReasonIsRefused() throws Exception {
        Hub hub = hub();
        CompletableFuture<BanResult> refused = hub.ban("Steve", "", null, "1234");
        ExecutionException e = assertThrows(ExecutionException.class, () -> await(refused));
        assertEquals(IllegalArgumentException.class, e.getCause().getClass());
        assertTrue(await(hub.bans()).isEmpty());
    }

    /** A pardon needs no reason, and the entry stays so a server that starts later is told to pardon too. */
    @Test
    void aPardonKeepsTheEntryMarkedPardoned() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        BanResult result = await(hub.pardon("steve", "5678"));
        assertTrue(result.isChanged());
        assertTrue(result.getAnswers().isEmpty());

        List<Ban> list = await(hub.bans());
        assertEquals(1, list.size());
        assertEquals("Steve", list.get(0).getName());
        assertEquals("griefing", list.get(0).getReason());
        assertTrue(list.get(0).isPardoned());
    }

    @Test
    void aPardonForAPlayerWhoIsNotBannedChangesNothing() throws Exception {
        Hub hub = hub();
        assertFalse(await(hub.pardon("Steve", "5678")).isChanged());
        assertTrue(await(hub.bans()).isEmpty());
    }

    @Test
    void aPardonWithANameThatIsNotAPlayerNameIsRefused() throws Exception {
        CompletableFuture<BanResult> refused = hub().pardon("@a", "5678");
        ExecutionException e = assertThrows(ExecutionException.class, () -> await(refused));
        assertEquals(IllegalArgumentException.class, e.getCause().getClass());
    }

    @Test
    void theListIsStillThereAfterTheHubStartsAgain() throws Exception {
        await(hub().ban("Steve", "griefing", null, "1234"));
        List<Ban> list = await(hub().bans());
        assertEquals(1, list.size());
        assertEquals("Steve", list.get(0).getName());
    }

    @Test
    void aBanFrameFromTheConsoleGoesOnTheListAndIsEnforced() throws Exception {
        Hub hub = hub();
        Connection connection = server.connect(hub);
        hub.frame(connection, PayloadCodec.encode(new C2SBan(1, "Griefer99", true, "griefing spawn", "console")));
        settle(hub);

        List<Ban> list = await(hub.bans());
        assertEquals(1, list.size());
        assertEquals("Griefer99", list.get(0).getName());
        assertEquals("console", list.get(0).getBy());
        // The server it came from is running, so it is told to ban too
        assertTrue(server.sentOne("runCommand"));
        assertTrue(server.sentOne("acknowledgement"));
    }

    @Test
    void aBanFrameFromAPlayerKeepsTheirUuidInLowerCase() throws Exception {
        Hub hub = hub();
        Connection connection = server.connect(hub);
        hub.frame(connection, PayloadCodec.encode(
                new C2SBan(1, "Griefer99", true, "griefing spawn", "069A79F4-44E9-4726-A5BE-FCA90E38AAF5")));
        settle(hub);

        assertEquals("069a79f4-44e9-4726-a5be-fca90e38aaf5", await(hub.bans()).get(0).getBy());
    }

    /** by goes into the ban file and the log, so only console or a UUID gets in; the server's own id is neither. */
    @Test
    void aBanFrameWithAByThatIsNotAUuidIsIgnoredAndStillAcknowledged() throws Exception {
        Hub hub = hub();
        Connection connection = server.connect(hub);
        hub.frame(connection, PayloadCodec.encode(new C2SBan(1, "Griefer99", true, "griefing spawn", "a5")));
        settle(hub);

        assertTrue(await(hub.bans()).isEmpty());
        assertFalse(server.sentOne("runCommand"));
        assertTrue(server.sentOne("acknowledgement"));
    }

    @Test
    void aBanFrameWithATargetThatIsNotANameIsIgnored() throws Exception {
        Hub hub = hub();
        Connection connection = server.connect(hub);
        hub.frame(connection, PayloadCodec.encode(new C2SBan(1, "@a", true, "griefing spawn", "console")));
        settle(hub);

        assertTrue(await(hub.bans()).isEmpty());
        assertFalse(server.sentOne("runCommand"));
    }

    @Test
    void aServerThatConnectsStartedGetsTheWholeList() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        server.connect(hub);
        settle(hub);

        List<S2CRunCommand> commands = server.commands();
        assertEquals(1, commands.size());
        assertEquals("ban", commands.get(0).getName());
        assertEquals("ban $args", commands.get(0).getDefaultCommand());
        assertEquals(Arrays.asList("Steve", "griefing"), commands.get(0).getArgs());
    }

    @Test
    void aBanWithALengthTellsThePlayerWhenItEnds() throws Exception {
        Hub hub = hub();
        server.connect(hub);
        long before = System.currentTimeMillis() / 1000;
        await(hub.ban("Steve", "griefing", 3600L, "1234"));
        settle(hub);

        BanResult again = await(hub.ban("Steve", "griefing", null, "1234"));
        long expires = await(hub.bans()).get(0).getExpires();
        assertFalse(again.isChanged());
        assertEquals(expires, again.getExpires(), "the end of the ban they already have");
        assertTrue(expires >= before + 3600 && expires <= before + 3610, "an hour from now, is " + (expires - before));
        String reason = server.commands().get(0).getArgs().get(1);
        assertTrue(reason.matches("griefing \\(until \\d{1,2} [A-Z][a-z]{2} \\d{4} \\d{2}:\\d{2} UTC\\)"), reason);
    }

    /** The ban ran out while the hub was down: it is lifted before any server is given the list. */
    @Test
    void aBanThatRanOutIsLiftedWhenTheHubStarts() throws Exception {
        Files.write(dir.resolve("bans.json"), ("[{\"name\":\"Steve\",\"reason\":\"griefing\",\"by\":\"1234\",\"at\":100,"
                + "\"pardoned\":false,\"expires\":200},{\"name\":\"Zed\",\"reason\":\"x\",\"by\":\"1234\",\"at\":100,"
                + "\"pardoned\":false}]").getBytes(StandardCharsets.UTF_8));
        Hub hub = hub();
        server.connect(hub);
        settle(hub);

        List<Ban> list = await(hub.bans());
        assertTrue(list.get(0).isPardoned(), "Steve's ban is over");
        assertFalse(list.get(1).isPardoned(), "Zed's never ends");
        assertEquals("pardon", server.commands().get(0).getName());
        assertEquals(Collections.singletonList("Steve"), server.commands().get(0).getArgs());
    }

    /** A pardon stays on the list so a server that was away when it happened still unbans the player. */
    @Test
    void aPardonedEntryIsReplayedAsAPardon() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        await(hub.pardon("Steve", "1234"));
        server.connect(hub);
        settle(hub);

        List<S2CRunCommand> commands = server.commands();
        assertEquals(1, commands.size());
        assertEquals("pardon", commands.get(0).getName());
        assertEquals("pardon $args", commands.get(0).getDefaultCommand());
        assertEquals(Collections.singletonList("Steve"), commands.get(0).getArgs());
    }

    /** A game may ask Mojang about a name on its own thread, so the next command waits for the answer to this one. */
    @Test
    void theListRunsOneCommandAtATime() throws Exception {
        Hub hub = hub();
        await(hub.ban("Alex", "spamming", null, "1234"));
        await(hub.ban("Steve", "griefing", null, "1234"));
        Connection connection = server.connect(hub);
        settle(hub);

        List<S2CRunCommand> first = server.commands();
        assertEquals(1, first.size());
        assertEquals("Alex", first.get(0).getArgs().get(0));

        // "not ok" is what a game answers for a player it has banned already; the list still moves on
        hub.frame(connection,
                PayloadCodec.encode(new C2SCommandResult(1, first.get(0).getId(), false, "already banned", false)));
        settle(hub);

        List<S2CRunCommand> both = server.commands();
        assertEquals(2, both.size());
        assertEquals("Steve", both.get(1).getArgs().get(0));
    }

    /** The game's console takes no ban command before the game runs. */
    @Test
    void aServerThatConnectsStillStartingGetsNothingYet() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        server.connect(hub, "starting");
        settle(hub);

        assertTrue(server.commands().isEmpty());
    }

    @Test
    void aServerThatReportsStartedLaterGetsTheWholeListThen() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        Connection connection = server.connect(hub, "starting");
        hub.frame(connection, PayloadCodec.encode(new C2SServerStatus(1, ServerState.STARTED)));
        settle(hub);

        List<S2CRunCommand> commands = server.commands();
        assertEquals(1, commands.size());
        assertEquals(Arrays.asList("Steve", "griefing"), commands.get(0).getArgs());
    }

    /** Only the change to started runs the list: a server that says started again was told already. */
    @Test
    void aServerThatIsStartedAlreadyIsNotToldAgain() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        Connection connection = server.connect(hub, "starting");
        hub.frame(connection, PayloadCodec.encode(new C2SServerStatus(1, ServerState.STARTED)));
        settle(hub);
        hub.frame(connection,
                PayloadCodec.encode(new C2SCommandResult(2, server.commands().get(0).getId(), true, "Banned Steve", false)));
        hub.frame(connection, PayloadCodec.encode(new C2SServerStatus(3, ServerState.STARTED)));
        settle(hub);

        assertEquals(1, server.commands().size());
    }

    /** The game stopped and started with the hub connection kept, so its ban file may be a fresh one. */
    @Test
    void aServerThatStopsAndStartsAgainGetsTheListAgain() throws Exception {
        Hub hub = hub();
        await(hub.ban("Steve", "griefing", null, "1234"));
        Connection connection = server.connect(hub);
        settle(hub);
        hub.frame(connection,
                PayloadCodec.encode(new C2SCommandResult(1, server.commands().get(0).getId(), true, "Banned Steve", false)));
        hub.frame(connection, PayloadCodec.encode(new C2SServerStatus(2, ServerState.STOPPING)));
        hub.frame(connection, PayloadCodec.encode(new C2SServerStatus(3, ServerState.STARTED)));
        settle(hub);

        assertEquals(2, server.commands().size());
    }
}
