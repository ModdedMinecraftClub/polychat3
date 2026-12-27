package club.moddedminecraft.polychat3.server.hub;

import static club.moddedminecraft.polychat3.server.hub.RecordingServer.await;
import static club.moddedminecraft.polychat3.server.hub.RecordingServer.settle;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Mutes that end, through a real hub thread with a mute file in a temp folder. */
class HubMuteTest {
    private static final String A = "069a79f4-44e9-4726-a5be-fca90e38aaf5";
    private static final String B = "ec561538-f3fd-461d-aff5-086b22154bce";

    @TempDir
    Path dir;

    private Hub hub() throws Exception {
        return new Hub("token", dir.resolve("mutes.json"), dir.resolve("bans.json"), dir.resolve("warns.json"),
                dir.resolve("whitelist.json"), 10);
    }

    @Test
    void aMuteThatRanOutIsLiftedWhenTheHubStarts() throws Exception {
        Files.write(dir.resolve("mutes.json"),
                ("[{\"uuid\":\"" + A + "\",\"expires\":200},\"" + B + "\"]").getBytes(StandardCharsets.UTF_8));
        settle(hub());
        assertEquals("[\"" + B + "\"]", saved(), "only the mute with no end is left");
    }

    @Test
    void aMuteWithALengthEndsThatLongFromNow() throws Exception {
        Hub hub = hub();
        long before = System.currentTimeMillis() / 1000;
        assertTrue(await(hub.mute(A, true, 3600L, "1234")));
        assertFalse(await(hub.mute(A, true, null, "1234")), "already muted");
        long expires = Long.parseLong(saved().replaceAll(".*\"expires\":(\\d+).*", "$1"));
        assertTrue(expires >= before + 3600 && expires <= before + 3610, "an hour from now, is " + (expires - before));
    }

    private String saved() throws Exception {
        return new String(Files.readAllBytes(dir.resolve("mutes.json")), StandardCharsets.UTF_8).replaceAll("\\s", "");
    }
}
