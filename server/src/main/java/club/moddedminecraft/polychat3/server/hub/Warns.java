package club.moddedminecraft.polychat3.server.hub;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.Protocol;

/**
 * Every warn given on the network, as in PROTOCOL.md "Warns", saved to a JSON file on every change so it survives hub
 * restarts. Only used on the hub thread.
 */
final class Warns {
    private static final Logger LOG = LoggerFactory.getLogger(Warns.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    /** Every warn, the oldest first. */
    private final List<Warn> warns = new ArrayList<>();

    Warns(Path file) {
        this.file = file;
    }

    /**
     * Reads the file. A missing file means nobody was ever warned.
     *
     * @throws IOException if the file can't be read or isn't a JSON array of warns, each with a player name, a
     *         reason and who gave it.
     */
    void load() throws IOException {
        if (Files.notExists(file)) {
            return;
        }
        Warn[] entries;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            entries = GSON.fromJson(reader, Warn[].class);
        } catch (JsonParseException e) {
            throw new IOException(file + " is not valid JSON: " + e.getMessage(), e);
        }
        if (entries == null) {
            throw new IOException(file + " is empty");
        }
        for (Warn entry : entries) {
            if (entry == null) {
                throw new IOException(file + " has null in its list");
            }
            // The name and the reason go into a game's console, so a file edited by hand is checked like a frame
            if (entry.getName() == null || !Protocol.PLAYER_NAME.matcher(entry.getName()).matches()) {
                throw new IOException(file + " has " + entry.getName() + ", which is not a player name");
            }
            if (entry.getReason() == null || !Protocol.REASON.matcher(entry.getReason()).matches()) {
                throw new IOException(file + " has no valid reason for " + entry.getName());
            }
            if (entry.getBy() == null) {
                throw new IOException(file + " doesn't say who warned " + entry.getName());
            }
            warns.add(entry);
        }
    }

    /**
     * Records a new warn, which the player has not been told about yet, and saves the list.
     *
     * @param name the player's Minecraft name.
     * @param uuid the player's Minecraft UUID, or null when it isn't known.
     * @param reason why, in one line.
     * @param by who warned them, as {@link Warn#getBy()} gives it.
     * @param at now, in seconds since the start of 1970.
     * @return the new warn.
     * @throws IllegalArgumentException if name is not a player name, reason is not a reason or by is null. The list
     *         then stays as it was, so it never holds a warn {@link #load} would refuse.
     */
    Warn add(String name, String uuid, String reason, String by, long at) {
        // A warn's name and reason follow the same rules as a ban's
        Bans.check(name, true, reason);
        if (by == null) {
            throw new IllegalArgumentException("nobody is named as warning");
        }
        Warn warn = new Warn(name, uuid, reason, by, at, false);
        warns.add(warn);
        save();
        return warn;
    }

    /**
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @return every warn that player was given, told or not, the oldest first. A copy.
     */
    List<Warn> of(String name) {
        List<Warn> found = new ArrayList<>();
        for (Warn warn : warns) {
            if (warn.getName().equalsIgnoreCase(name)) {
                found.add(warn);
            }
        }
        return found;
    }

    /**
     * The warns a player still has to be shown, for when they join a game server.
     *
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @return every warn that player was given and has not been told about, the oldest first. A copy.
     */
    List<Warn> untold(String name) {
        List<Warn> found = new ArrayList<>();
        for (Warn warn : warns) {
            if (warn.getName().equalsIgnoreCase(name) && !warn.isTold()) {
                found.add(warn);
            }
        }
        return found;
    }

    /**
     * Marks a warn as shown to the player, and saves the list. Does nothing for a warn that is not in the list, which
     * happens when two game servers were asked to show the same warn and the second answer finds it marked already.
     *
     * @param warn the warn, as {@link #add} or {@link #untold} gave it.
     */
    void told(Warn warn) {
        int index = warns.indexOf(warn);
        if (index < 0) {
            return;
        }
        warns.set(index, new Warn(warn.getName(), warn.getUuid(), warn.getReason(), warn.getBy(), warn.getAt(), true));
        save();
    }

    /** Saves the list. A failure is logged and the list in memory stays in use. */
    private void save() {
        try {
            JsonFiles.write(file, GSON.toJson(warns));
        } catch (IOException e) {
            LOG.error("Couldn't save {}; the change is lost when the hub restarts", file, e);
        }
    }
}
