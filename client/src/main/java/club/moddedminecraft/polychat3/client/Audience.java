package club.moddedminecraft.polychat3.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import club.moddedminecraft.polychat3.core.client.Links;

import computer.heather.goagnostic.api.baseclasses.GoAgnosticMod;
import computer.heather.goagnostic.api.command.CommandResult;
import computer.heather.goagnostic.api.util.player.Player;

/**
 * The players who see Polychat lines: everyone on this server except those who ran /polychat silence, who still
 * get the hub's own messages. Kept in a file, so a silenced player stays silenced after a restart. Game thread only.
 */
final class Audience {
    /** UUIDs of the players who silenced Polychat. */
    private final Set<String> silenced = new HashSet<>();
    /** Where silenced is kept: one UUID on each line. */
    private final Path file;
    private final GoAgnosticMod.Logger logger;

    /** @param file where the silenced players are kept; a missing file means nobody is silenced. */
    Audience(Path file, GoAgnosticMod.Logger logger) {
        this.file = file;
        this.logger = logger;
        load();
    }

    /** Fills silenced from the file. If it can't be read, logs that and starts with nobody silenced. */
    private void load() {
        if (Files.notExists(file)) {
            return;
        }
        try {
            silenced.addAll(Files.readAllLines(file, StandardCharsets.UTF_8));
        } catch (IOException e) {
            logger.warn("Couldn't read " + file + ", so nobody is silenced: " + e);
        }
    }

    /** Writes silenced to the file, in place of what it held. If that fails, logs it and keeps the set in memory. */
    private void save() {
        try {
            Files.write(file, silenced);
        } catch (IOException e) {
            logger.warn("Couldn't save " + file + "; the change is lost when the server restarts: " + e);
        }
    }

    /** Silences Polychat for this player, or shows it again if already silenced. Returns true if now silenced. */
    boolean toggle(String uuid) {
        if (silenced.contains(uuid)) {
            silenced.remove(uuid);
            save();
            return false;
        } else {
            silenced.add(uuid);
            save();
            return true;
        }
    }

    /**
     * Sends a line to every online player, silenced or not. For the hub's own messages (broadcasts, restart
     * warnings), which /polychat silence must not hide.
     */
    void showAll(String line) {
        for (Player player : PolychatClient.instance().getServer().getPlayers()) {
            send(player, line);
        }
    }

    /** Sends a line to every online player who hasn't silenced Polychat. */
    void show(String line) {
        for (Player player : PolychatClient.instance().getServer().getPlayers()) {
            if (!silenced.contains(player.getUUID())) {
                send(player, line);
            }
        }
    }

    /**
     * Sends one player a line. A line with a web address goes through the game's own tellraw command, since
     * sendMessage can't make it clickable; as plain text if that fails.
     */
    private static void send(Player player, String line) {
        if (Links.in(line)) {
            CommandResult result = PolychatClient.instance().getServer()
                    .executeCommand("tellraw " + player.getName() + " " + Links.json(line));
            if (Boolean.TRUE.equals(result.getSuccess())) {
                return;
            }
        }
        player.sendMessage(line);
    }
}
