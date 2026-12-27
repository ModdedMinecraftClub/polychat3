package club.moddedminecraft.polychat3.server.hub;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.Protocol;

/**
 * The network's whitelist: one entry for each player who was ever added, saved to a JSON file on every change so it
 * survives hub restarts. Only used on the hub thread.
 */
final class Whitelist {
    private static final Logger LOG = LoggerFactory.getLogger(Whitelist.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    /** Every entry, by the player's name in lower case, sorted so the file stays stable. */
    private final Map<String, WhitelistEntry> entries = new TreeMap<>();

    Whitelist(Path file) {
        this.file = file;
    }

    /**
     * Reads the file. A missing file means nobody was ever added.
     *
     * @throws IOException if the file can't be read or isn't a JSON array of entries, each with a player name and
     *         who added them.
     */
    void load() throws IOException {
        if (Files.notExists(file)) {
            return;
        }
        WhitelistEntry[] loaded;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            loaded = GSON.fromJson(reader, WhitelistEntry[].class);
        } catch (JsonParseException e) {
            throw new IOException(file + " is not valid JSON: " + e.getMessage(), e);
        }
        if (loaded == null) {
            throw new IOException(file + " is empty");
        }
        for (WhitelistEntry entry : loaded) {
            if (entry == null) {
                throw new IOException(file + " has null in its list");
            }
            // The name goes into a game's console at every replay, so a file edited by hand is checked like a command
            if (entry.getName() == null || !Protocol.PLAYER_NAME.matcher(entry.getName()).matches()) {
                throw new IOException(file + " has " + entry.getName() + ", which is not a player name");
            }
            if (entry.getBy() == null) {
                throw new IOException(file + " doesn't say who added " + entry.getName());
            }
            entries.put(key(entry.getName()), entry);
        }
    }

    /**
     * Puts players on the whitelist, and saves it once if that changed it. A player who was taken off is put back; a
     * player who is on it stays as they are.
     *
     * @param names the players' Minecraft names; upper and lower case don't matter.
     * @param by who added them, as {@link WhitelistEntry#getBy()} gives it.
     * @param at now, in seconds since the start of 1970.
     * @return the names that were not on the list before, in the order given.
     * @throws IllegalArgumentException if one of the names is not a player name; the list then stays as it was.
     */
    List<String> add(List<String> names, String by, long at) {
        check(names);
        List<String> added = new ArrayList<>();
        for (String name : names) {
            WhitelistEntry old = entries.get(key(name));
            if (old == null || old.isRemoved()) {
                entries.put(key(name), new WhitelistEntry(name, by, at, false));
                added.add(name);
            }
        }
        if (!added.isEmpty()) {
            save();
        }
        return added;
    }

    /**
     * Takes players off the whitelist, and saves it once if that changed it. Their entries stay, marked as removed.
     *
     * @param names the players' Minecraft names; upper and lower case don't matter.
     * @param by who took them off, as {@link WhitelistEntry#getBy()} gives it.
     * @param at now, in seconds since the start of 1970.
     * @return the names that were on the list until now, in the order given, each spelled as it was when added.
     * @throws IllegalArgumentException if one of the names is not a player name; the list then stays as it was.
     */
    List<String> remove(List<String> names, String by, long at) {
        check(names);
        List<String> removed = new ArrayList<>();
        for (String name : names) {
            WhitelistEntry old = entries.get(key(name));
            if (old != null && !old.isRemoved()) {
                entries.put(key(name), new WhitelistEntry(old.getName(), by, at, true));
                removed.add(old.getName());
            }
        }
        if (!removed.isEmpty()) {
            save();
        }
        return removed;
    }

    /** @return every entry, on the list and removed, sorted by name. A copy. */
    List<WhitelistEntry> list() {
        return new ArrayList<>(entries.values());
    }

    /** Checks every name before any of them reaches the list or a game's console. */
    private static void check(List<String> names) {
        for (String name : names) {
            if (name == null || !Protocol.PLAYER_NAME.matcher(name).matches()) {
                throw new IllegalArgumentException("not a player name");
            }
        }
    }

    /** Saves the list. A failure is logged and the list in memory stays in use. */
    private void save() {
        try {
            JsonFiles.write(file, GSON.toJson(entries.values()));
        } catch (IOException e) {
            LOG.error("Couldn't save {}; the change is lost when the hub restarts", file, e);
        }
    }

    /** The key an entry is kept under: one player's name is the same in any mix of upper and lower case. */
    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
