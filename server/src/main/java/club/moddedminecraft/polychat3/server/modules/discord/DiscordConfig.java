package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import club.moddedminecraft.polychat3.server.modules.discord.applications.ApplicationsConfig;

/**
 * config/discord.jsonc: the bot's token, the channel where game chat and Discord chat meet, who may run the
 * commands that change a game server, and the bot's info message: its channel, its text, the servers it lists
 * and its link buttons.
 */
public class DiscordConfig {
    /** The most characters Discord takes as the text of one message, line breaks included. */
    static final int MAX_INFO_TEXT = 2000;
    /** The most buttons Discord takes under one message: five rows of five. */
    static final int MAX_INFO_LINKS = 25;

    //These match the exact names in the jsonc config
    private String bot_token;
    private String chat_channel_id;
    private List<String> admin_role_ids;
    private List<String> moderator_role_ids;
    private String info_channel_id;
    private List<String> info_text;
    private List<InfoServer> info_servers;
    private List<InfoLink> info_links;
    private GameModerationConfig game_moderation;
    private ApplicationsConfig applications;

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
     * The ids of the Discord roles whose members may moderate players: ban, unban, warn, mute and unmute. An admin
     * may do all of that too, without being listed here. Empty if the key is missing, as in a config file from
     * before it.
     */
    public List<String> getModeratorRoleIds() {
        if (moderator_role_ids == null) {
            return Collections.emptyList();
        }
        return moderator_role_ids;
    }

    /**
     * The id of the Discord channel where the bot keeps its info message up to date. Null or empty when the key is
     * missing or left empty, and then there is no info message.
     */
    public String getInfoChannelId() {
        return info_channel_id;
    }

    /** @return true if the config names an info channel, so the bot keeps an info message. */
    public boolean hasInfoChannel() {
        return info_channel_id != null && !info_channel_id.isEmpty();
    }

    /**
     * The lines of text at the top of the info message, in order. Empty if the key is missing, as in a config file
     * from before it.
     */
    public List<String> getInfoText() {
        if (info_text == null) {
            return Collections.emptyList();
        }
        return info_text;
    }

    /**
     * The game servers the info message lists, in the order to show them. Empty if the key is missing, as in a
     * config file from before it.
     */
    public List<InfoServer> getInfoServers() {
        if (info_servers == null) {
            return Collections.emptyList();
        }
        return info_servers;
    }

    /**
     * The buttons under the info message that each open a web page, in the order to show them. Empty if the key is
     * missing, as in a config file from before it.
     */
    public List<InfoLink> getInfoLinks() {
        if (info_links == null) {
            return Collections.emptyList();
        }
        return info_links;
    }

    /**
     * @return true if the bot offers /ban, /unban, /warn, /bans and /warnings. False when the "game_moderation"
     *         object is missing, as in a config file from before it, or its "enabled" is missing or false.
     */
    public boolean isGameModeration() {
        if (game_moderation != null) {
            return game_moderation.isEnabled();
        }
        return false;
    }

    /**
     * @return true if people can apply to join a game server through the bot. False when the "applications" object
     *         is missing, as in a config file from before it, or its "enabled" is missing or false.
     */
    public boolean isApplications() {
        if (applications != null) {
            return applications.isEnabled();
        }
        return false;
    }

    /** The "applications" object. Null when the config has none, so ask {@link #isApplications()} first. */
    public ApplicationsConfig getApplications() {
        return applications;
    }

    /**
     * The settings that differ between this config and another and that the bot only reads when the hub starts, so
     * a /reload can't apply them. Both configs must have passed {@link #validate()}.
     *
     * @param loaded the config a /reload read.
     * @return the key names as the file spells them, in the file's order; empty when a reload applies everything.
     */
    List<String> needRestart(DiscordConfig loaded) {
        List<String> keys = new ArrayList<>();
        if (!loaded.getBotToken().equals(getBotToken())) {
            keys.add("bot_token");
        }
        if (!loaded.getChatChannelId().equals(getChatChannelId())) {
            keys.add("chat_channel_id");
        }

        // A missing key and an empty one both mean "no info channel", so they count as the same
        if (!infoChannel().equals(loaded.infoChannel())) {
            keys.add("info_channel_id");
        }
        // Through the method, not the field: a config without the object is one where it is off
        if (isGameModeration() != loaded.isGameModeration()) {
            keys.add("game_moderation.enabled");
        }
        // Switched on or off, in either direction
        if (isApplications() != loaded.isApplications()) {
            keys.add("applications.enabled");
        } else if (isApplications()) {
            // On in both. The bot keeps the three channels it found when the hub started
            if (!applications.getApplyChannelId().equals(loaded.getApplications().getApplyChannelId())) {
                keys.add("applications.apply_channel_id");
            }
            if (!applications.getResultsChannelId().equals(loaded.getApplications().getResultsChannelId())) {
                keys.add("applications.results_channel_id");
            }
            if (!applications.getStaffChannelId().equals(loaded.getApplications().getStaffChannelId())) {
                keys.add("applications.staff_channel_id");
            }
        }
        return keys;
    }

    /** The info channel's id, or empty text when the config names none. */
    private String infoChannel() {
        return hasInfoChannel() ? info_channel_id : "";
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
        for (String role : getModeratorRoleIds()) {
            if (role == null || !role.matches("\\d+")) {
                throw new IllegalArgumentException("moderator_role_ids must hold role ids, digits only, has " + role);
            }
        }
        if (hasInfoChannel() && !info_channel_id.matches("\\d+")) {
            throw new IllegalArgumentException(
                    "info_channel_id must be a channel id, digits only, is " + info_channel_id);
        }
        // The bot finds its info message as its own newest message in the channel, so it must post nothing else there
        if (hasInfoChannel() && info_channel_id.equals(chat_channel_id)) {
            throw new IllegalArgumentException("info_channel_id must not be the chat channel");
        }
        for (String text : getInfoText()) {
            if (text == null) {
                throw new IllegalArgumentException("info_text must hold text, has null");
            }
        }
        int length = String.join("\n", getInfoText()).length();
        if (length > MAX_INFO_TEXT) {
            throw new IllegalArgumentException(
                    "info_text must be at most " + MAX_INFO_TEXT + " characters in all, is " + length);
        }
        Set<String> listed = new HashSet<>();
        for (InfoServer server : getInfoServers()) {
            if (server == null) {
                throw new IllegalArgumentException("info_servers must hold servers, has null");
            }
            server.validate();
            // add gives false when the set already holds the id
            if (!listed.add(server.getId())) {
                throw new IllegalArgumentException("info_servers lists " + server.getId() + " twice");
            }
        }
        if (getInfoLinks().size() > MAX_INFO_LINKS) {
            throw new IllegalArgumentException(
                    "info_links must hold at most " + MAX_INFO_LINKS + " links, has " + getInfoLinks().size());
        }
        for (InfoLink link : getInfoLinks()) {
            if (link == null) {
                throw new IllegalArgumentException("info_links must hold links, has null");
            }
            link.validate();
        }
        if (isApplications()) {
            applications.validate();
        }
    }
}