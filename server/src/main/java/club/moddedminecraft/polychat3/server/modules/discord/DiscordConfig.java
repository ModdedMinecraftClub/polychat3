package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.Collections;
import java.util.List;

/**
 * config/discord.jsonc: the bot's token, the channel where game chat and Discord chat meet, and who may run the
 * commands that change a game server.
 */
public class DiscordConfig {
    //These match the exact names in the jsonc config
    private String bot_token;
    private String chat_channel_id;
    private List<String> admin_role_ids;

    /** The bot's token from the Discord Developer Portal. A secret: never log it or put it in a message. */
    public String getBotToken() {
        return bot_token;
    }

    /** The id of the Discord channel that shows game chat, and whose messages go to the game servers. */
    public String getChatChannelId() {
        return chat_channel_id;
    }

    /**
     * The ids of the Discord roles whose members may run commands that change a game server, such as /restart.
     * Empty if the key is missing, as in a config file from before it, and then nobody may.
     */
    public List<String> getAdminRoleIds() {
        if (admin_role_ids == null) {
            return Collections.emptyList();
        }
        return admin_role_ids;
    }

    /**
     * @throws IllegalArgumentException naming the first setting that is missing or invalid, never showing the token
     */
    public void validate() {
        if (bot_token == null || bot_token.trim().isEmpty()) {
            throw new IllegalArgumentException("bot_token must be set");
        }
        if (chat_channel_id == null || !chat_channel_id.matches("\\d+")) {
            throw new IllegalArgumentException(
                    "chat_channel_id must be a channel id, digits only, is " + chat_channel_id);
        }
        for (String role : getAdminRoleIds()) {
            if (role == null || !role.matches("\\d+")) {
                throw new IllegalArgumentException("admin_role_ids must hold role ids, digits only, has " + role);
            }
        }
    }
}