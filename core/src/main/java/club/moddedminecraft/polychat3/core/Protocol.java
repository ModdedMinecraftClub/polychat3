package club.moddedminecraft.polychat3.core;

import java.util.regex.Pattern;

/**
 * Constants both ends must agree on. See PROTOCOL.md.
 */
public final class Protocol {
    /** Both ends must use exactly this version. Stays 1 until the first release, then goes up each release. */
    public static final int VERSION = 1;
    /** Largest encoded frame either side accepts, in bytes. */
    public static final int MAX_FRAME_BYTES = 1_048_576; // 1 MiB
    /** A valid server id: 1 to 16 lowercase letters, digits, {@code _} or {@code -}. */
    public static final Pattern SERVER_ID = Pattern.compile("[a-z0-9_-]{1,16}");
    /**
     * A valid Minecraft player name: 1 to 16 letters, digits or {@code _}. Nothing else may reach a game's console
     * as a name: the game reads {@code @a} there as every player.
     */
    public static final Pattern PLAYER_NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    /**
     * A valid reason for a ban or a warn: 1 to 200 characters on one line, not starting with a space, and without
     * {@code @}, which the game could read as a selector such as {@code @a}.
     */
    public static final Pattern REASON = Pattern.compile("[^@\\s][^@\\r\\n]{0,199}");
    /** A valid mod loader in {@code serverInfo}: 1 to 16 lowercase letters, for example {@code neoforge}. */
    public static final Pattern LOADER = Pattern.compile("[a-z]{1,16}");
    /**
     * A valid Minecraft version in {@code serverInfo}: 1 to 16 lowercase letters, digits, {@code .} or {@code -},
     * starting with a letter or digit, for example {@code 1.7.10}.
     */
    public static final Pattern MINECRAFT = Pattern.compile("[a-z0-9][a-z0-9.-]{0,15}");

    /** Client shutting down, after sending {@code serverStatus} {@code stopped} or {@code crashed}. */
    public static final int CLOSE_NORMAL = 1000;
    /** Hub shutting down or restarting. */
    public static final int CLOSE_GOING_AWAY = 1001;
    /** Frame larger than {@link #MAX_FRAME_BYTES}. */
    public static final int CLOSE_TOO_BIG = 1009;
    /** First frame was not a valid {@code handshake}, or none came in time. */
    public static final int CLOSE_BAD_HANDSHAKE = 4000;
    /** Wrong token. */
    public static final int CLOSE_BAD_TOKEN = 4001;
    /** Version differs from {@link #VERSION}. */
    public static final int CLOSE_BAD_VERSION = 4002;
    /** Invalid server id, or one a hub module has claimed. */
    public static final int CLOSE_BAD_SERVER_ID = 4003;
    /** Replaced by a newer connection with the same server id. */
    public static final int CLOSE_REPLACED = 4004;
    /** Binary frame, or three invalid frames in a row. */
    public static final int CLOSE_PROTOCOL_ERROR = 4005;

    private Protocol() {
    }
}
