package club.moddedminecraft.polychat3.server.hub;

/**
 * One player's entry in the network's ban list. An unban keeps the entry and marks it pardoned, so a game server
 * that was away for the unban still gets it. Never changed: a change puts a new entry in its place.
 */
public final class Ban {
    private final String name;
    private final String uuid;
    private final String reason;
    private final String by;
    private final long at;
    private final boolean pardoned;
    /** Null for a ban that never ends, also in a file written before bans could end. */
    private final Long expires;

    /** A ban that never ends. */
    public Ban(String name, String uuid, String reason, String by, long at, boolean pardoned) {
        this(name, uuid, reason, by, at, pardoned, null);
    }

    public Ban(String name, String uuid, String reason, String by, long at, boolean pardoned, Long expires) {
        this.name = name;
        this.uuid = uuid;
        this.reason = reason;
        this.by = by;
        this.at = at;
        this.pardoned = pardoned;
        this.expires = expires;
    }

    /** @return the player's Minecraft name, as it was spelled when they were banned. */
    public String getName() {
        return name;
    }

    /**
     * @return the player's Minecraft UUID, dashed, or null when they were on no game server at the time. Only a
     *         record: the game's own ban command takes a name.
     */
    public String getUuid() {
        return uuid;
    }

    /** @return why they were banned, in one line. */
    public String getReason() {
        return reason;
    }

    /**
     * @return who banned them: a Minecraft UUID for a ban made in game, {@code console} for one from a server
     *         console, or the Discord user id for one from Discord.
     */
    public String getBy() {
        return by;
    }

    /** @return when they were banned, in seconds since the start of 1970. */
    public long getAt() {
        return at;
    }

    /** @return true if they were unbanned since, so game servers are told to pardon them. */
    public boolean isPardoned() {
        return pardoned;
    }

    /** @return when the ban ends by itself, in seconds since the start of 1970, or null when it never does. */
    public Long getExpires() {
        return expires;
    }
}
