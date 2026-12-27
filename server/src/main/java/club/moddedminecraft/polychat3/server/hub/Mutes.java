package club.moddedminecraft.polychat3.server.hub;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonPrimitive;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The network's mute list, as in PROTOCOL.md "Mutes": Minecraft UUIDs, saved to a JSON file on every change so it
 * survives hub restarts. Only used on the hub thread.
 */
final class Mutes {
    private static final Logger LOG = LoggerFactory.getLogger(Mutes.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    /**
     * By lowercase dashed UUID, sorted so the file stays stable: when the mute ends, in seconds since the start of
     * 1970, or null for never.
     */
    private final Map<String, Long> muted = new TreeMap<>();

    Mutes(Path file) {
        this.file = file;
    }

    /**
     * Reads the file. A missing file means nobody is muted.
     *
     * @throws IOException if the file can't be read or isn't a JSON array in which every entry is a UUID, for a mute
     *         with no end, or an object with a uuid and an expires.
     */
    void load() throws IOException {
        if (Files.notExists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonElement list = GSON.fromJson(reader, JsonElement.class);
            if (list == null || !list.isJsonArray()) {
                throw new IOException(file + " is not a JSON array");
            }
            for (JsonElement entry : list.getAsJsonArray()) {
                add(entry);
            }
        } catch (JsonParseException e) {
            throw new IOException(file + " is not valid JSON: " + e.getMessage(), e);
        }
    }

    /** Puts one entry of the file in the list. */
    private void add(JsonElement entry) throws IOException {
        Entry read = new Entry(null, null);
        if (entry.isJsonPrimitive()) {
            read = new Entry(entry.getAsString(), null);
        } else if (entry.isJsonObject()) {
            read = GSON.fromJson(entry, Entry.class);
            if (read.expires == null) {
                throw new IOException(
                        file + " has a mute with no expires; write one that never ends as its UUID alone");
            }
        }
        if (read.uuid == null) {
            throw new IOException(file + " has a mute with no UUID");
        }
        try {
            muted.put(normalise(read.uuid), read.expires);
        } catch (IllegalArgumentException e) {
            throw new IOException(file + " has " + read.uuid + ", which is not a UUID", e);
        }
    }

    /**
     * Mutes or unmutes target, and saves the list if that changed it. A player who is muted stays as they are, also
     * when expires is another time.
     *
     * @param expires when the mute ends by itself, in seconds since the start of 1970, or null for never and for an
     *        unmute.
     * @return true if the list changed.
     * @throws IllegalArgumentException if target isn't a UUID.
     */
    boolean set(String target, boolean mute, Long expires) {
        String uuid = normalise(target);
        if (muted.containsKey(uuid) == mute) {
            return false;
        }
        if (mute) {
            muted.put(uuid, expires);
        } else {
            muted.remove(uuid);
        }
        save();
        return true;
    }

    /** @return true if uuid is muted, false if it isn't or isn't a UUID. */
    boolean isMuted(String uuid) {
        try {
            // Not get: it gives null both for nobody and for a mute with no end
            return muted.containsKey(normalise(uuid));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** @return every muted UUID, sorted. A copy. */
    List<String> list() {
        return new ArrayList<>(muted.keySet());
    }

    /**
     * The players whose mute has run out. Changes nothing: the caller unmutes them.
     *
     * @param now in seconds since the start of 1970.
     * @return their UUIDs, sorted.
     */
    List<String> expired(long now) {
        List<String> uuids = new ArrayList<>();
        for (Map.Entry<String, Long> entry : muted.entrySet()) {
            if (entry.getValue() != null && entry.getValue() <= now) {
                uuids.add(entry.getKey());
            }
        }
        return uuids;
    }

    /** Saves the list. A failure is logged and the list in memory stays in use. */
    private void save() {
        JsonArray list = new JsonArray();
        for (Map.Entry<String, Long> entry : muted.entrySet()) {
            // A mute with no end stays a bare UUID, as in files written before mutes could end
            list.add(entry.getValue() == null ? new JsonPrimitive(entry.getKey())
                    : GSON.toJsonTree(new Entry(entry.getKey(), entry.getValue())));
        }
        try {
            JsonFiles.write(file, GSON.toJson(list));
        } catch (IOException e) {
            LOG.error("Couldn't save {}; the change is lost when the hub restarts", file, e);
        }
    }

    /** @throws IllegalArgumentException if uuid isn't a dashed UUID. */
    static String normalise(String uuid) {
        String normalised = UUID.fromString(uuid).toString();
        if (!normalised.equalsIgnoreCase(uuid)) {
            throw new IllegalArgumentException("not a dashed UUID: " + uuid);
        }
        return normalised;
    }

    /** A mute that ends, as the file holds it. */
    private static final class Entry {
        private final String uuid;
        private final Long expires;

        Entry(String uuid, Long expires) {
            this.uuid = uuid;
            this.expires = expires;
        }
    }
}
