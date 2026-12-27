package club.moddedminecraft.polychat3.server.modules.discord;

import club.moddedminecraft.polychat3.core.Protocol;

/**
 * One entry of info_servers in config/discord.jsonc: a game server the info message lists, with what staff want
 * shown about it. Only the id is needed; whether the server is up and who is on it comes from the hub.
 */
public class InfoServer {
    //These match the exact names in the jsonc config
    private String id;
    private String name;
    private String address;
    private String minecraft;
    private String pack_version;
    private String note;

    /** For Gson, which fills the fields in from the config. */
    InfoServer() {
    }

    /** An entry for a server the config doesn't list: only its id, so everything shown is what it reports itself. */
    InfoServer(String id) {
        this.id = id;
    }

    /** The server's id, the one it connects to the hub with, for example a5. */
    public String getId() {
        return id;
    }

    /** The name to show. Empty if the config gives none, and then the name the server itself reports is shown. */
    public String getName() {
        return orEmpty(name);
    }

    /** The address players connect to. Empty if the config gives none, and then the server's own is shown. */
    public String getAddress() {
        return orEmpty(address);
    }

    /** The Minecraft version the server runs, for example 1.21.1. Empty if the config gives none. */
    public String getMinecraft() {
        return orEmpty(minecraft);
    }

    /** The version of the modpack, for example 5.4. Empty if the config gives none. */
    public String getPackVersion() {
        return orEmpty(pack_version);
    }

    /** A line of extra information about the server. Empty if the config gives none. */
    public String getNote() {
        return orEmpty(note);
    }

    /**
     * @throws IllegalArgumentException if the id is missing or isn't a valid server id.
     */
    void validate() {
        if (getId() == null || !Protocol.SERVER_ID.matcher(getId()).matches()) {
            throw new IllegalArgumentException(
                    "info_servers needs an id of 1 to 16 lowercase letters, digits, _ or -, has " + id);
        }
    }

    /** A key left out of the config is null; callers get an empty text instead, so they need no null test. */
    private static String orEmpty(String text) {
        return text == null ? "" : text;
    }
}
