package club.moddedminecraft.polychat3.server.modules.discord.applications;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The "applications" object in config/discord.jsonc: whether people can apply to join a game server through the bot,
 * the channels it uses for that and the servers they can apply for.
 */
public class ApplicationsConfig {
    /** The most characters the lines of "text" may have in all, which is what one Discord message holds. */
    static final int MAX_TEXT = 2000;
    /** The most servers people can choose from, which is what one pick list in a Discord form holds. */
    static final int MAX_SERVERS = 25;

    //These match the exact names in the jsonc config
    private boolean enabled;
    private String apply_channel_id;
    private String results_channel_id;
    private String staff_channel_id;
    private List<String> text;
    private String promote_command = "ranks add $args member";
    private List<ApplicationServer> servers;

    /** @return true if applications are switched on. False when the key is missing. */
    public boolean isEnabled() {
        return enabled;
    }

    /** The id of the Discord channel where the bot keeps the message with the Apply button. */
    public String getApplyChannelId() {
        return apply_channel_id;
    }

    /**
     * The id of the Discord channel where the bot tells applicants whether they were approved. May be the channel
     * with the Apply button.
     */
    public String getResultsChannelId() {
        return results_channel_id;
    }

    /** The id of the Discord channel where the bot posts each application for staff to approve or reject. */
    public String getStaffChannelId() {
        return staff_channel_id;
    }

    /** The lines of text above the Apply button, in order. Empty if the key is missing. */
    public List<String> getText() {
        if (text == null) {
            return Collections.emptyList();
        }
        return text;
    }

    /**
     * The console command that promotes an approved applicant on a game server; $args in it is replaced by the
     * player's Minecraft name. A game server can have its own, under the name promote in the mod's "commands".
     */
    public String getPromoteCommand() {
        return promote_command;
    }

    /** The game servers people can apply for, in the order the form lists them. Empty if the key is missing. */
    public List<ApplicationServer> getServers() {
        if (servers == null) {
            return Collections.emptyList();
        }
        return servers;
    }

    /**
     * @param id a game server's id.
     * @return the entry of "servers" with that id, or null when people can't apply for that server.
     */
    public ApplicationServer server(String id) {
        for (ApplicationServer server : getServers()) {
            if (server != null && server.getId() != null && server.getId().equals(id)) {
                return server;
            }
        }
        return null;
    }

    /**
     * Checks every setting but "enabled". Only called when applications are switched on, so a config that leaves
     * them off needs none of the other keys.
     *
     * @throws IllegalArgumentException naming the first setting that is missing or invalid.
     */
    public void validate() {
        if (apply_channel_id == null || !apply_channel_id.matches("\\d+")) {
            throw new IllegalArgumentException(
                    "applications.apply_channel_id must be a channel id, digits only, is " + apply_channel_id);
        }
        if (results_channel_id == null || !results_channel_id.matches("\\d+")) {
            throw new IllegalArgumentException(
                    "applications.results_channel_id must be a channel id, digits only, is " + results_channel_id);
        }
        if (staff_channel_id == null || !staff_channel_id.matches("\\d+")) {
            throw new IllegalArgumentException(
                    "applications.staff_channel_id must be a channel id, digits only, is " + staff_channel_id);
        }
        // Applicants read the apply and results channels, and must not see the staff's posts
        if (staff_channel_id.equals(apply_channel_id)) {
            throw new IllegalArgumentException("applications.staff_channel_id must not be the apply channel");
        }
        if (staff_channel_id.equals(results_channel_id)) {
            throw new IllegalArgumentException("applications.staff_channel_id must not be the results channel");
        }
        // Without $args the player's name has nowhere to go
        if (promote_command == null || !promote_command.contains("$args")) {
            throw new IllegalArgumentException(
                    "applications.promote_command must contain $args, is " + promote_command);
        }

        for (String line : getText()) {
            if (line == null) {
                throw new IllegalArgumentException("applications.text must hold text, has null");
            }
        }
        int length = String.join("\n", getText()).length();
        if (length > MAX_TEXT) {
            throw new IllegalArgumentException(
                    "applications.text must be at most " + MAX_TEXT + " characters in all, is " + length);
        }

        if (getServers().isEmpty()) {
            throw new IllegalArgumentException("applications.servers must list at least one server");
        }
        if (getServers().size() > MAX_SERVERS) {
            throw new IllegalArgumentException(
                    "applications.servers must list at most " + MAX_SERVERS + " servers, has " + getServers().size());
        }
        Set<String> listed = new HashSet<>();
        for (ApplicationServer server : getServers()) {
            if (server == null) {
                throw new IllegalArgumentException("applications.servers must hold servers, has null");
            }
            server.validate();
            if (!listed.add(server.getId())) {
                throw new IllegalArgumentException("applications.servers lists " + server.getId() + " twice");
            }
        }
    }
}
