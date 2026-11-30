package club.moddedminecraft.polychat3.server.modules.restarts;

import club.moddedminecraft.polychat3.core.Protocol;

/**
 * One entry of servers in config/restarts.jsonc: a game server to restart, and how long it runs between two
 * restarts.
 */
public class RestartSchedule {
    /** The longest time between two restarts, 30 days. A larger number is far more likely a typing mistake. */
    static final double MAX_HOURS = 720;

    //These match the exact names in the jsonc config
    private String id;
    private double every_hours;

    /** The server's id, the one it connects to the hub with, for example a5. */
    public String getId() {
        return id;
    }

    /** Hours the server runs before it is restarted. May have a fraction: 0.5 is half an hour. */
    public double getEveryHours() {
        return every_hours;
    }

    /**
     * @throws IllegalArgumentException if the id is missing or isn't a valid server id, or if every_hours is
     *         missing, not a number, 0 or less, or more than MAX_HOURS.
     */
    void validate() {
        if (getId() == null || !Protocol.SERVER_ID.matcher(getId()).matches()) {
            throw new IllegalArgumentException(
                    "servers needs an id of 1 to 16 lowercase letters, digits, _ or -, has " + id);
        }
        if (!(getEveryHours() > 0 && getEveryHours() <= MAX_HOURS)) {
            throw new IllegalArgumentException(
                    "every_hours for " + id + " must be more than 0 and at most " + MAX_HOURS + ", is " + every_hours);
        }
    }
}
