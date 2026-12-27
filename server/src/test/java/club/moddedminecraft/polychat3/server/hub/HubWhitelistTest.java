package club.moddedminecraft.polychat3.server.hub;

import static club.moddedminecraft.polychat3.server.hub.RecordingServer.await;
import static club.moddedminecraft.polychat3.server.hub.RecordingServer.settle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;

/** The whitelist through a real hub thread, with a game server whose socket only records what the hub sends it. */
class HubWhitelistTest {
    @TempDir
    Path dir;

    private final RecordingServer server = new RecordingServer();
    /** The seq of the last event sent to the hub. */
    private long seq;

    private Hub hub() throws Exception {
        return new Hub("token", dir.resolve("mutes.json"), dir.resolve("bans.json"), dir.resolve("warns.json"),
                dir.resolve("whitelist.json"), 10);
    }

    @Test
    void withNoServerRunningTheListChangesAndNobodyIsTold() throws Exception {
        Hub hub = hub();
        WhitelistResult result = await(hub.whitelist(Arrays.asList("Steve", "Alex"), "1234"));
        assertEquals(Arrays.asList("Steve", "Alex"), result.getChanged());
        assertTrue(result.getAnswers().isEmpty());
        assertEquals(2, await(hub.whitelist()).size());
    }

    @Test
    void aRunningServerIsToldAboutEveryNameOneAtATime() throws Exception {
        Hub hub = hub();
        server.connect(hub);
        WhitelistResult result = await(hub.whitelist(Arrays.asList("Steve", "Alex"), "1234"));
        List<CompletableFuture<C2SCommandResult>> answers = result.getAnswers().get("a5");
        assertEquals(Collections.singleton("a5"), result.getAnswers().keySet());
        assertEquals(2, answers.size());

        settle(hub);
        assertEquals(Collections.singletonList("whitelistAdd: whitelist add Steve"), told());
        answerLast(hub, true, "Added Steve to the whitelist");
        assertEquals(Arrays.asList("whitelistAdd: whitelist add Steve", "whitelistAdd: whitelist add Alex"), told());
        answerLast(hub, false, "That player does not exist");
        // In the order of the names
        assertTrue(await(answers.get(0)).isOk());
        assertEquals("That player does not exist", await(answers.get(1)).getOutput());
    }

    @Test
    void onlyThePlayersWhoWereNotOnItAreSent() throws Exception {
        Hub hub = hub();
        await(hub.whitelist(Collections.singletonList("Steve"), "1234"));
        WhitelistResult result = await(hub.whitelist(Arrays.asList("steve", "Alex"), "1234"));
        assertEquals(Collections.singletonList("Alex"), result.getChanged());
    }

    @Test
    void aChangeThatChangesNothingTellsNobody() throws Exception {
        Hub hub = hub();
        server.connect(hub);
        WhitelistResult result = await(hub.unwhitelist(Collections.singletonList("Steve"), "1234"));
        settle(hub);
        assertTrue(result.getChanged().isEmpty());
        assertTrue(result.getAnswers().isEmpty());
        assertTrue(told().isEmpty());
    }

    @Test
    void aRemovalRunsTheRemoveCommand() throws Exception {
        Hub hub = hub();
        await(hub.whitelist(Collections.singletonList("Steve"), "1234"));
        server.connect(hub);
        settle(hub);
        answerLast(hub, true, "Added Steve to the whitelist");
        await(hub.unwhitelist(Collections.singletonList("steve"), "1234"));
        settle(hub);
        assertEquals(Arrays.asList("whitelistAdd: whitelist add Steve", "whitelistRemove: whitelist remove Steve"),
                told());
    }

    @Test
    void aBadNameIsRefusedAndNobodyIsAdded() throws Exception {
        Hub hub = hub();
        CompletableFuture<WhitelistResult> refused = hub.whitelist(Arrays.asList("Steve", "@a"), "1234");
        ExecutionException e = assertThrows(ExecutionException.class, () -> await(refused));
        assertEquals(IllegalArgumentException.class, e.getCause().getClass());
        assertTrue(await(hub.whitelist()).isEmpty());
    }

    @Test
    void aServerThatStartsGetsTheBansThenTheWholeWhitelist() throws Exception {
        Hub hub = hub();
        await(hub.whitelist(Arrays.asList("Alex", "Steve"), "1234"));
        await(hub.unwhitelist(Collections.singletonList("Alex"), "1234"));
        await(hub.ban("Griefer", "griefing", null, "1234"));
        server.connect(hub);
        settle(hub);
        answerLast(hub, true, "");
        answerLast(hub, false, "Player is not whitelisted");
        assertEquals(Arrays.asList("ban: ban Griefer griefing", "whitelistRemove: whitelist remove Alex",
                "whitelistAdd: whitelist add Steve"), told());
    }

    @Test
    void theListIsStillThereAfterTheHubStartsAgain() throws Exception {
        await(hub().whitelist(Collections.singletonList("Steve"), "1234"));
        List<WhitelistEntry> list = await(hub().whitelist());
        assertEquals("Steve", list.get(0).getName());
        assertFalse(list.get(0).isRemoved());
    }

    /** What the hub has asked the server to run so far: each command's name and the line the game runs. */
    private List<String> told() throws Exception {
        List<String> told = new ArrayList<>();
        for (S2CRunCommand command : server.commands()) {
            told.add(command.getName() + ": " + command.commandLine(null));
        }
        return told;
    }

    /** Answers the last command the hub sent. */
    private void answerLast(Hub hub, boolean ok, String output) throws Exception {
        List<S2CRunCommand> commands = server.commands();
        server.send(hub, new C2SCommandResult(++seq, commands.get(commands.size() - 1).getId(), ok, output, false));
        settle(hub);
    }
}
