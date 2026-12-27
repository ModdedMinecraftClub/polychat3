package club.moddedminecraft.polychat3.client;

import java.util.HashSet;
import java.util.Set;

import club.moddedminecraft.polychat3.core.client.Links;

import computer.heather.goagnostic.api.command.CommandResult;
import computer.heather.goagnostic.api.util.player.Player;

/**
 * The players who see Polychat lines: everyone on this server except those who ran /polychat silence, who still
 * get the hub's own messages. In memory only, so a restart shows Polychat to everyone again. Game thread only.
 */
final class Audience {
    /** UUIDs of the players who silenced Polychat. */
    private final Set<String> silenced = new HashSet<>();

    /** Silences Polychat for this player, or shows it again if already silenced. Returns true if now silenced. */
    boolean toggle(String uuid) {
        if (silenced.contains(uuid)) {
            silenced.remove(uuid);
            return false;
        } else {
            silenced.add(uuid);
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
