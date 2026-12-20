package club.moddedminecraft.polychat3.core.payloads.c2s;

/**
 * Which mod loader and Minecraft version this server runs. Sent once the game knows them, and again after every
 * {@code handshakeAccepted}.
 */
public final class C2SServerInfo extends C2SEvent {
    public static final String TYPE = "serverInfo";

    private final String loader;
    private final String minecraft;

    public C2SServerInfo(long seq, String loader, String minecraft) {
        super(seq);
        this.loader = loader;
        this.minecraft = minecraft;
    }

    @Override
    public String type() {
        return TYPE;
    }

    /**
     * @return the mod loader in lower case, for example {@code forge}, {@code neoforge} or {@code fabric}.
     */
    public String getLoader() {
        return this.loader;
    }

    /**
     * @return the Minecraft version the mod was built for, for example {@code 1.7.10} or {@code 1.12}.
     */
    public String getMinecraft() {
        return this.minecraft;
    }
}
