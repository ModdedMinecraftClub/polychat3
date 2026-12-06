package club.moddedminecraft.polychat3.core.payloads.c2s;

/**
 * A staff member on this server warned a player.
 */
public final class C2SWarn extends C2SEvent {
    public static final String TYPE = "warn";

    private final String target;
    private final String reason;
    private final String by;

    public C2SWarn(long seq, String target, String reason, String by) {
        super(seq);
        this.target = target;
        this.reason = reason;
        this.by = by;
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * @return the Minecraft name of the player being warned.
     */
    public String getTarget() {
        return target;
    }

    /**
     * @return what the warn is for, in one line. Never empty.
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
