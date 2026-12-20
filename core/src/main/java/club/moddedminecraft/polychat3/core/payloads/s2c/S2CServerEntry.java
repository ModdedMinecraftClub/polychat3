package club.moddedminecraft.polychat3.core.payloads.s2c;

import java.util.List;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;

/**
 * One server in the hub's roster, as sent in {@code handshakeAccepted.servers}.
 */
public final class S2CServerEntry {
    private final String id;
    private final String name;
    private final String colour;
    private final String address;
    private final int maxPlayers;
    private final String loader;
    private final String minecraft;
    private final ServerState state;
    private final List<PlayerInfo> players;

    public S2CServerEntry(String id, String name, String colour, String address, int maxPlayers, String loader,
            String minecraft, ServerState state, List<PlayerInfo> players) {
        this.id = id;
        this.name = name;
        this.colour = colour;
        this.address = address;
        this.maxPlayers = maxPlayers;
        this.loader = loader;
        this.minecraft = minecraft;
        this.state = state;
        this.players = players;
    }

    /**
     * @return server id.
     */
    public String getId() {
        return id;
    }

    /**
     * @return display name.
     */
    public String getName() {
        return name;
    }

    /**
     * @return one of the 16 Minecraft colour names.
     */
    public String getColour() {
        return colour;
    }

    /**
     * @return the address players connect to.
     */
    public String getAddress() {
        return address;
    }

    /**
     * @return player limit.
     */
    public int getMaxPlayers() {
        return maxPlayers;
    }

    /**
     * @return the mod loader from the server's last {@code serverInfo}, for example {@code forge}; empty text if it
     *         has sent none.
     */
    public String getLoader() {
        return loader;
    }

    /**
     * @return the Minecraft version from the server's last {@code serverInfo}, for example {@code 1.12}; empty text
     *         if it has sent none.
     */
    public String getMinecraft() {
        return minecraft;
    }

    /**
     * @return current state, including {@code OFFLINE} and {@code UNRESPONSIVE}.
     */
    public ServerState getState() {
        return state;
    }

    /**
     * @return every player online; empty unless the server is running.
     */
    public List<PlayerInfo> getPlayers() {
        return players;
    }
}
