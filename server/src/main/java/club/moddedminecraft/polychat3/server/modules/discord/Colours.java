package club.moddedminecraft.polychat3.server.modules.discord;

/** The colours of the bar at the left of the bot's embeds. */
public final class Colours {
    /** All is well: every server is online, or an application is approved. */
    public static final int GREEN = 0x57F287;
    /** Something needs a look: some server is not online, or an application waits for a decision. */
    public static final int ORANGE = 0xE67E22;
    /** No server is running, or an application is rejected. */
    public static final int RED = 0xED4245;

    private Colours() {
    }
}
