package club.moddedminecraft.polychat3.server.modules.discord;

/** config/discord.jsonc: the bot's token and the channel where game chat and Discord chat meet. */
public class DiscordConfig {
    //These match the exact names in the jsonc config
    private String bot_token;
    private String chat_channel_id;

    /** The bot's token from the Discord Developer Portal. A secret: never log it or put it in a message. */
    public String getBotToken() {
        return bot_token;
    }

    /** The id of the Discord channel that shows game chat, and whose messages go to the game servers. */
    public String getChatChannelId() {
        return chat_channel_id;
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
    }
}