package club.moddedminecraft.polychat3.core.payloads.c2s;

/**
 * A staff member on this server banned or unbanned a player across the network.
 */
public final class C2SBan extends C2SEvent {
    public static final String TYPE = "ban";

    private final String target;
    private final boolean banned;
    private final String reason;
    private final String by;

    public C2SBan(long seq, String target, boolean banned, String reason, String by) {
        super(seq);
        this.target = target;
        this.banned = banned;
        this.reason = reason;
        this.by = by;
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * @return the Minecraft name of the player being banned or unbanned. A name, not a UUID: the game's own ban
     *         command takes nothing else.
     */
    public String getTarget() {
        return target;
    }

    /**
     * @return true to ban, false to unban.
     */
    public boolean isBanned() {
        return banned;
    }

    /**
     * @return why, in one line. Empty text when no reason was given, which only an unban may do.
     */
    public String getReason() {
        return reason;
    }

    /**
     * @return Minecraft UUID of the staff member who did it, or {@code console} for the server console.
     */
    public String getBy() {
        return by;
    }
}
