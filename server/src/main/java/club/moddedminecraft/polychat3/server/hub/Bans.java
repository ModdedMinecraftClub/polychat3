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
 * The network's ban list, as in PROTOCOL.md "Bans": one entry for each player who was ever banned, saved to a JSON
 * file on every change so it survives hub restarts. Only used on the hub thread.
 */
final class Bans {
    private static final Logger LOG = LoggerFactory.getLogger(Bans.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path file;
    /** Every entry, by the player's name in lower case, sorted so the file stays stable. */
    private final Map<String, Ban> bans = new TreeMap<>();

    Bans(Path file) {
        this.file = file;
    }

    /**
     * Reads the file. A missing file means nobody was ever banned.
     *
     * @throws IOException if the file can't be read or isn't a JSON array of entries, each with a player name, a
     *         reason and who banned them.
     */
    void load() throws IOException {
        if (Files.notExists(file)) {
            return;
        }
        Ban[] entries;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            entries = GSON.fromJson(reader, Ban[].class);
        } catch (JsonParseException e) {
            throw new IOException(file + " is not valid JSON: " + e.getMessage(), e);
        }
        if (entries == null) {
            throw new IOException(file + " is empty");
        }
        for (Ban entry : entries) {
            if (entry == null) {
                throw new IOException(file + " has null in its list");
            }
            // The name goes into a game's console at every replay, so a file edited by hand is checked like a frame
            if (entry.getName() == null || !Protocol.PLAYER_NAME.matcher(entry.getName()).matches()) {
                throw new IOException(file + " has " + entry.getName() + ", which is not a player name");
            }
            if (entry.getReason() == null || !Protocol.REASON.matcher(entry.getReason()).matches()) {
                throw new IOException(file + " has no valid reason for " + entry.getName());
            }
            if (entry.getBy() == null) {
                throw new IOException(file + " doesn't say who banned " + entry.getName());
            }
            bans.put(key(entry.getName()), entry);
        }
    }

    /**
     * Bans a player, and saves the list if that changed it. A player who was unbanned is banned again, with the new
     * reason; a player who is banned stays as they are.
     *
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @param uuid the player's Minecraft UUID, or null when it isn't known.
     * @param reason why, in one line.
     * @param by who banned them, as {@link Ban#getBy()} gives it.
     * @param at now, in seconds since the start of 1970.
     * @param expires when the ban ends by itself, in seconds since the start of 1970, or null for never.
     * @return true if the list changed, false if the player was already banned.
     * @throws IllegalArgumentException if name is not a player name, reason is not a reason or by is null. The
     *         list then stays as it was, so it never holds an entry {@link #load} would refuse.
     */
    boolean ban(String name, String uuid, String reason, String by, long at, Long expires) {
        check(name, true, reason);
        if (by == null) {
            throw new IllegalArgumentException("nobody is named as banning");
        }
        Ban old = bans.get(key(name));
        if (old != null && !old.isPardoned()) {
            return false;
        }
        bans.put(key(name), new Ban(name, uuid, reason, by, at, false, expires));
        save();
        return true;
    }

    /**
     * The players whose ban has run out and who are not unbanned yet. Changes nothing: the caller unbans them.
     *
     * @param now in seconds since the start of 1970.
     * @return their names, sorted.
     */
    List<String> expired(long now) {
        List<String> names = new ArrayList<>();
        for (Ban ban : bans.values()) {
            if (!ban.isPardoned() && ban.getExpires() != null && ban.getExpires() <= now) {
                names.add(ban.getName());
            }
        }
        return names;
    }

    /**
     * Unbans a player, and saves the list if that changed it. The entry stays, marked as pardoned.
     *
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @return true if the list changed, false if the player wasn't banned.
     */
    boolean pardon(String name) {
        Ban old = bans.get(key(name));
        if (old == null || old.isPardoned()) {
            return false;
        }
        bans.put(key(name), new Ban(old.getName(), old.getUuid(), old.getReason(), old.getBy(), old.getAt(), true));
        save();
        return true;
    }

    /**
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @return the player's entry, banned or pardoned, or null when they were never banned.
     */
    Ban entry(String name) {
        return bans.get(key(name));
    }

    /** @return every entry, banned and pardoned, sorted by name. A copy. */
    List<Ban> list() {
        return new ArrayList<>(bans.values());
    }

    /**
     * Checks what a ban or an unban was given, as in PROTOCOL.md "Bans", before any of it reaches the list or a
     * game's console. An unban may leave the reason empty.
     *
     * @param name the player's Minecraft name.
     * @param banned true for a ban, false for an unban.
     * @param reason why.
     * @throws IllegalArgumentException if name is not a player name or reason is not a reason; null is neither.
     *         Its message never repeats what was given, which can be any length.
     */
    static void check(String name, boolean banned, String reason) {
        if (name == null || !Protocol.PLAYER_NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("not a player name");
        }
        if (reason == null) {
            throw new IllegalArgumentException("not a reason");
        }
        boolean needsReason = banned || !reason.isEmpty();
        if (needsReason && !Protocol.REASON.matcher(reason).matches()) {
            throw new IllegalArgumentException("not a reason");
        }
    }

    /** Saves the list. A failure is logged and the list in memory stays in use. */
    private void save() {
        try {
            JsonFiles.write(file, GSON.toJson(bans.values()));
        } catch (IOException e) {
            LOG.error("Couldn't save {}; the change is lost when the hub restarts", file, e);
        }
    }

    /** The key an entry is kept under: one player's name is the same in any mix of upper and lower case. */
    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
