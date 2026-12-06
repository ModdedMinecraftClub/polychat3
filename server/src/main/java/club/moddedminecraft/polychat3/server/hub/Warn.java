package club.moddedminecraft.polychat3.server.hub;

/**
 * One warn a staff member gave a player, as in PROTOCOL.md "Warns". A player can have any number. Never changed: a
 * warn the player has been told about is put in its place as a new one.
 */
public final class Warn {
    private final String name;
    private final String uuid;
    private final String reason;
    private final String by;
    private final long at;
    private final boolean told;

    public Warn(String name, String uuid, String reason, String by, long at, boolean told) {
        this.name = name;
        this.uuid = uuid;
        this.reason = reason;
        this.by = by;
        this.at = at;
        this.told = told;
    }

    /** @return the player's Minecraft name, as it was spelled when they were warned. */
    public String getName() {
        return name;
    }

    /** @return the player's Minecraft UUID, dashed, or null when they were on no game server at the time. */
    public String getUuid() {
        return uuid;
    }

    /** @return why they were warned, in one line. */
    public String getReason() {
        return reason;
    }

    /**
     * @return who warned them: a Minecraft UUID for a warn made in game, {@code console} for one from a server
     *         console, or the Discord user id for one from Discord.
     */
    public String getBy() {
        return by;
    }

    /** @return when they were warned, in seconds since the start of 1970. */
    public long getAt() {
        return at;
    }

    /** @return true once a game server has shown the player this warn; until then it waits for their next join. */
    public boolean isTold() {
        return told;
    }
}
