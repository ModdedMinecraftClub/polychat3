package club.moddedminecraft.polychat3.server.hub;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Hub.call with a real hub thread and no sockets. Each wait is short, so a task that never answers fails fast. */
class HubCallTest {
    @TempDir
    Path dir;

    private Hub hub() throws Exception {
        return new Hub("token", dir.resolve("mutes.json"), dir.resolve("bans.json"), dir.resolve("warns.json"),
                dir.resolve("whitelist.json"), 10);
    }

    @Test
    void theTaskRunsOnTheHubThreadAndItsAnswerComesBack() throws Exception {
        CompletableFuture<String> thread = hub().call(() -> Thread.currentThread().getName());
        assertEquals("polychat-hub", thread.get(2, TimeUnit.SECONDS));
    }

    /** Without this the caller would wait for ever: the hub only logs what a task throws. */
    @Test
    void aTaskThatThrowsStillAnswers() throws Exception {
        CompletableFuture<String> failed = hub().call(() -> {
            throw new IllegalStateException("broken");
        });
        ExecutionException e = assertThrows(ExecutionException.class, () -> failed.get(2, TimeUnit.SECONDS));
        assertEquals("broken", e.getCause().getMessage());
    }

    /** The hub thread must outlive a failing task, or nothing after it would ever run. */
    @Test
    void theHubStillWorksAfterATaskThatThrew() throws Exception {
        Hub hub = hub();
        hub.call(() -> {
            throw new IllegalStateException("broken");
        });
        assertEquals("after", hub.call(() -> "after").get(2, TimeUnit.SECONDS));
    }
}
