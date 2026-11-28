package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.List;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

/** Finds the player a command such as /mute names. */
final class Players {
    private Players() {
    }

    /**
     * @param servers every server in the roster, as serverList() gives them.
     * @param name the player name someone typed; upper and lower case don't matter.
     * @return the UUID of every online player with that name, each UUID once. Empty when nobody online has the
     *         name. One player on two servers is one UUID; more than one UUID means two players share the name.
     */
    static List<String> uuidsNamed(List<S2CServerEntry> servers, String name) {
        List<String> uuids = new ArrayList<>();
        for (S2CServerEntry server : servers) {
            for (PlayerInfo player : server.getPlayers()) {
                if (player.getName().equalsIgnoreCase(name) && !uuids.contains(player.getUuid())) {
                    uuids.add(player.getUuid());
                }
            }
        }
        return uuids;
    }

    /**
     * @param servers every server in the roster, as serverList() gives them.
     * @param uuid a player's UUID; upper and lower case don't matter.
     * @return the name of the online player with that UUID, as their game server spells it, or null when no such
     *         player is online.
     */
    static String nameOf(List<S2CServerEntry> servers, String uuid) {
        for (S2CServerEntry server : servers) {
            for (PlayerInfo player : server.getPlayers()) {
                if (player.getUuid().equalsIgnoreCase(uuid)) {
                    return player.getName();
                }
            }
        }
        return null;
    }
}
