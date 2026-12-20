package club.moddedminecraft.polychat3.server.modules.discord.applications;

import club.moddedminecraft.polychat3.core.Protocol;

/**
 * One entry of "servers" under "applications" in config/discord.jsonc: a game server people can apply for, with the
 * Discord role an approved applicant gets.
 */
public class ApplicationServer {
    /** The longest name Discord shows as one choice of a pick list. */
    static final int MAX_NAME = 100;

    //These match the exact names in the jsonc config
    private String id;
    private String name;
    private String role_id;

    /** The server's id, the one it connects to the hub with, for example a5. */
    public String getId() {
        return id;
    }

    /** The name the form's pick list shows for this server, for example All the Mods 5. */
    public String getName() {
        return name;
    }

    /** The id of the Discord role an approved applicant gets. */
    public String getRoleId() {
        return role_id;
    }

    /**
     * @throws IllegalArgumentException if the id is missing or isn't a valid server id, if the name is missing, blank
     *         or longer than {@link #MAX_NAME} characters, or if the role id is missing or isn't a number.
     */
    void validate() {
        if (getId() == null || !Protocol.SERVER_ID.matcher(getId()).matches()) {
            throw new IllegalArgumentException(
                    "applications.servers needs an id of 1 to 16 lowercase letters, digits, _ or -, has " + id);
        }
        if (getName() == null || getName().trim().isEmpty() || getName().length() > MAX_NAME) {
            throw new IllegalArgumentException(
                    "applications.servers needs a name that is not null, not blank, and at most " + MAX_NAME
                            + " characters, has " + name);
        }
        if (getRoleId() == null || !getRoleId().matches("\\d+")) {
            throw new IllegalArgumentException(
                    "applications.servers needs a role_id that is not null and only digits, has " + role_id);
        }
    }
}
