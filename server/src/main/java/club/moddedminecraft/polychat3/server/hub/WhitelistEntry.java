package club.moddedminecraft.polychat3.server.hub;

/**
 * One player's entry in the network's whitelist. Taking a player off keeps the entry and marks it removed, so a game
 * server that was away at the time still gets it. Never changed: a change puts a new entry in its place.
 */
public final class WhitelistEntry {
    private final String name;
    private final String by;
    private final long at;
    private final boolean removed;

    public WhitelistEntry(String name, String by, long at, boolean removed) {
        this.name = name;
        this.by = by;
        this.at = at;
        this.removed = removed;
    }

    /** @return the player's Minecraft name, as it was spelled when they were added. */
    public String getName() {
        return name;
    }

    /** @return who made the last change to this entry, for example a Discord user id. */
    public String getBy() {
        return by;
    }

    /** @return when that change was made, in seconds since the start of 1970. */
    public long getAt() {
        return at;
    }

    /** @return true if they were taken off since, so game servers are told to remove them. */
    public boolean isRemoved() {
        return removed;
    }
}
