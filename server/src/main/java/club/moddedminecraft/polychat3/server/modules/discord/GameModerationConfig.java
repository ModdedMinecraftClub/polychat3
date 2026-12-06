package club.moddedminecraft.polychat3.server.modules.discord;

/**
 * The "game_moderation" object in config/discord.jsonc: whether the bot offers the commands that ban, unban and warn
 * players on the game servers.
 */
public class GameModerationConfig {
    //This matches the exact name in the jsonc config
    private boolean enabled;

    /** @return true if the commands are switched on. False when the key is missing. */
    public boolean isEnabled() {
        return enabled;
    }
}
