package club.moddedminecraft.polychat3.server.hub;

import static club.moddedminecraft.polychat3.server.hub.RecordingServer.await;
import static club.moddedminecraft.polychat3.server.hub.RecordingServer.settle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerJoin;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerList;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SWarn;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;

/**
 * Warns through a real hub thread, with the warns in a temp folder: Hub.warn and warnings as a module calls them, for
 * a player on no game server and for one on a game server whose socket only records what the hub sends it, then the
 * warns that wait for a player and are shown when they join, then the c2s warn frame from a game server.
 */
class HubWarnTest {
    private static final String UUID = "069a79f4-44e9-4726-a5be-fca90e38aaf5";

    @TempDir
    Path dir;

    private final RecordingServer server = new RecordingServer();

    private Hub hub() throws Exception {
        return new Hub("token", dir.resolve("mutes.json"), dir.resolve("bans.json"), dir.resolve("warns.json"),
                dir.resolve("whitelist.json"), 10);
    }

    /** Connects the game server in a state and has it report Steve as its only player. */
    private void steveIsOn(Hub hub, String state) throws Exception {
        server.connect(hub, state);
        server.send(hub, new C2SPlayerList(1, Collections.singletonList(new PlayerInfo("Steve", UUID))));
        settle(hub);
    }

    @Test
    void aWarnForAPlayerOnNoServerIsRecordedAndWaits() throws Exception {
        Hub hub = hub();
        assertNull(await(hub.warn("Steve", "spamming chat", "1234")), "no server was asked to show it");

        List<Warn> warnings = await(hub.warnings("steve"));
        assertEquals(1, warnings.size());
        assertEquals("Steve", warnings.get(0).getName());
        assertNull(warnings.get(0).getUuid());
        assertEquals("spamming chat", warnings.get(0).getReason());
        assertEquals("1234", warnings.get(0).getBy());
        assertFalse(warnings.get(0).isTold());
    }

    @Test
    void aWarnForAPlayerWhoIsOnlineIsShownAtOnce() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "started");
        assertEquals("a5", await(hub.warn("steve", "spamming chat", "1234")));
        settle(hub);

        List<S2CRunCommand> commands = server.commands();
        assertEquals(1, commands.size());
        assertEquals("warn", commands.get(0).getName());
        assertEquals("tell $args", commands.get(0).getDefaultCommand());
        assertEquals(Arrays.asList("steve", "You have been warned: spamming chat"), commands.get(0).getArgs());
        assertEquals(UUID, await(hub.warnings("Steve")).get(0).getUuid(), "the roster knew who steve is");
        assertFalse(await(hub.warnings("Steve")).get(0).isTold(), "the game has not answered yet");
    }

    @Test
    void theWarnIsToldOnceTheGameSaysItShowedIt() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "started");
        await(hub.warn("Steve", "spamming chat", "1234"));
        settle(hub);
        server.send(hub, new C2SCommandResult(2, server.commands().get(0).getId(), true, "", false));
        settle(hub);

        assertTrue(await(hub.warnings("Steve")).get(0).isTold());
    }

    /** The player left between the warn and the tell, so it waits for their next join. */
    @Test
    void aGameThatCouldNotShowItLeavesTheWarnWaiting() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "started");
        await(hub.warn("Steve", "spamming chat", "1234"));
        settle(hub);
        server.send(hub, new C2SCommandResult(2, server.commands().get(0).getId(), false, "Player not found", false));
        settle(hub);

        assertFalse(await(hub.warnings("Steve")).get(0).isTold());
    }

    /** A game that is still starting takes no command, so the warn waits. */
    @Test
    void aPlayerOnAServerThatIsNotStartedIsNotToldYet() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "starting");
        assertNull(await(hub.warn("Steve", "spamming chat", "1234")));
        settle(hub);

        assertTrue(server.commands().isEmpty());
        assertFalse(await(hub.warnings("Steve")).get(0).isTold());
    }

    /** The game would take {@code @a} as everyone online, so it must never reach the warns or a console. */
    @Test
    void aNameOrAReasonThatIsNotOneIsRefused() throws Exception {
        Hub hub = hub();
        CompletableFuture<String> badName = hub.warn("@a", "spamming chat", "1234");
        ExecutionException e = assertThrows(ExecutionException.class, () -> await(badName));
        assertEquals(IllegalArgumentException.class, e.getCause().getClass());

        CompletableFuture<String> badReason = hub.warn("Steve", "hi @a", "1234");
        e = assertThrows(ExecutionException.class, () -> await(badReason));
        assertEquals(IllegalArgumentException.class, e.getCause().getClass());

        assertTrue(await(hub.warnings("Steve")).isEmpty());
    }

    @Test
    void aPlayerCanBeWarnedSeveralTimes() throws Exception {
        Hub hub = hub();
        await(hub.warn("Steve", "spamming chat", "1234"));
        await(hub.warn("Steve", "spamming again", "5678"));

        List<Warn> warnings = await(hub.warnings("Steve"));
        assertEquals(2, warnings.size());
        assertEquals("spamming chat", warnings.get(0).getReason());
        assertEquals("spamming again", warnings.get(1).getReason());
    }

    @Test
    void theWarnsAreStillThereAfterTheHubStartsAgain() throws Exception {
        await(hub().warn("Steve", "spamming chat", "1234"));
        assertEquals(1, await(hub().warnings("Steve")).size());
    }

    @Test
    void aWaitingWarnIsShownWhenThePlayerJoins() throws Exception {
        Hub hub = hub();
        await(hub.warn("Steve", "spamming chat", "1234"));
        await(hub.warn("Steve", "spamming again", "1234"));
        server.connect(hub);
        server.send(hub, new C2SPlayerJoin(1, "Steve", UUID, 1));
        settle(hub);

        List<S2CRunCommand> commands = server.commands();
        assertEquals(2, commands.size(), "one tell for each warn that waits");
        assertEquals("warn", commands.get(0).getName());
        assertEquals(Arrays.asList("Steve", "You have been warned: spamming chat"), commands.get(0).getArgs());
        assertEquals(Arrays.asList("Steve", "You have been warned: spamming again"), commands.get(1).getArgs());

        server.send(hub, new C2SCommandResult(2, commands.get(0).getId(), true, "", false));
        server.send(hub, new C2SCommandResult(3, commands.get(1).getId(), true, "", false));
        settle(hub);
        assertTrue(await(hub.warnings("Steve")).get(0).isTold());
        assertTrue(await(hub.warnings("Steve")).get(1).isTold());
    }

    @Test
    void aWarnThatWasShownIsNotShownAgainAtTheNextJoin() throws Exception {
        Hub hub = hub();
        await(hub.warn("Steve", "spamming chat", "1234"));
        server.connect(hub);
        server.send(hub, new C2SPlayerJoin(1, "Steve", UUID, 1));
        settle(hub);
        server.send(hub, new C2SCommandResult(2, server.commands().get(0).getId(), true, "", false));
        server.send(hub, new C2SPlayerJoin(3, "Steve", UUID, 1));
        settle(hub);

        assertEquals(1, server.commands().size());
    }

    /** What a frame calls the player is not checked; the warn's own name was, so only that goes to the game. */
    @Test
    void theTellUsesTheWarnsOwnNameNotTheFrames() throws Exception {
        Hub hub = hub();
        await(hub.warn("Steve", "spamming chat", "1234"));
        server.connect(hub);
        server.send(hub, new C2SPlayerJoin(1, "STEVE", UUID, 1));
        settle(hub);

        assertEquals("Steve", server.commands().get(0).getArgs().get(0));
    }

    @Test
    void aJoinByAPlayerWithNothingWaitingSendsNothing() throws Exception {
        Hub hub = hub();
        await(hub.warn("Alex", "swearing", "1234"));
        server.connect(hub);
        server.send(hub, new C2SPlayerJoin(1, "Steve", UUID, 1));
        settle(hub);

        assertTrue(server.commands().isEmpty());
    }

    /** After a reconnect or a hub restart a server's players come as one list, with no join for any of them. */
    @Test
    void aWaitingWarnIsShownToAPlayerWhoIsOnAServerWhenItConnects() throws Exception {
        Hub hub = hub();
        await(hub.warn("Steve", "spamming chat", "1234"));
        await(hub.warn("Alex", "swearing", "1234"));
        steveIsOn(hub, "started");

        List<S2CRunCommand> commands = server.commands();
        assertEquals(1, commands.size(), "Steve is in the list, Alex is not");
        assertEquals(Arrays.asList("Steve", "You have been warned: spamming chat"), commands.get(0).getArgs());
    }

    @Test
    void aWarnFrameFromTheConsoleIsRecordedAndShownToAnOnlinePlayer() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "started");
        server.send(hub, new C2SWarn(2, "Steve", "spamming chat", "console"));
        settle(hub);

        List<Warn> warnings = await(hub.warnings("Steve"));
        assertEquals(1, warnings.size());
        assertEquals("spamming chat", warnings.get(0).getReason());
        assertEquals("console", warnings.get(0).getBy());
        assertEquals(UUID, warnings.get(0).getUuid());
        // The server the frame came from is the one Steve is on, so it is asked to show it
        assertEquals(1, server.commands().size());
        assertEquals("warn", server.commands().get(0).getName());
        assertTrue(server.sentOne("acknowledgement"));
    }

    @Test
    void aWarnFrameFromAPlayerKeepsTheirUuidInLowerCase() throws Exception {
        Hub hub = hub();
        server.connect(hub);
        server.send(hub, new C2SWarn(1, "Steve", "spamming chat", "EC561538-F3FD-461D-AFF5-086B22154BCE"));
        settle(hub);

        assertEquals("ec561538-f3fd-461d-aff5-086b22154bce", await(hub.warnings("Steve")).get(0).getBy());
    }

    /** by goes into the warns file and the log, so only console or a UUID gets in; the server's own id is neither. */
    @Test
    void aWarnFrameWithAByThatIsNotAUuidIsIgnoredAndStillAcknowledged() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "started");
        server.send(hub, new C2SWarn(2, "Steve", "spamming chat", "a5"));
        settle(hub);

        assertTrue(await(hub.warnings("Steve")).isEmpty());
        assertTrue(server.commands().isEmpty());
        assertTrue(server.sentOne("acknowledgement"));
    }

    @Test
    void aWarnFrameWithATargetOrAReasonThatIsNotOneIsIgnored() throws Exception {
        Hub hub = hub();
        steveIsOn(hub, "started");
        server.send(hub, new C2SWarn(2, "@a", "spamming chat", "console"));
        server.send(hub, new C2SWarn(3, "Steve", "hi @a", "console"));
        server.send(hub, new C2SWarn(4, "Steve", "", "console"));
        settle(hub);

        assertTrue(await(hub.warnings("Steve")).isEmpty());
        assertTrue(await(hub.warnings("@a")).isEmpty());
        assertTrue(server.commands().isEmpty());
    }
}
