package club.moddedminecraft.polychat3.server.hub;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Writes the JSON files the hub and its modules keep their lists in, such as the mute list. */
public final class JsonFiles {
    private JsonFiles() {
    }

    /**
     * Puts json in file, in place of what it held.
     *
     * @throws IOException if the file can't be written; the old file is then still whole.
     */
    public static void write(Path file, String json) throws IOException {
        // Written next to the file and then moved over it, so a crash mid-write never leaves half a file
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, json.getBytes(StandardCharsets.UTF_8));
        Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
