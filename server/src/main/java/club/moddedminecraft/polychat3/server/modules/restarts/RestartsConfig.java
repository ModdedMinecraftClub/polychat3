package club.moddedminecraft.polychat3.server.modules.restarts;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** config/restarts.jsonc: which game servers are restarted and how often, and when their players are warned. */
public class RestartsConfig {
    //These match the exact names in the jsonc config
    private List<Integer> warnings_s = Arrays.asList(300, 60, 30, 10);
    private List<RestartSchedule> servers;

    /**
     * Seconds before a restart at which the server's players are told, in any order. Empty means a restart
     * without a warning. The default if the key is missing is 300, 60, 30 and 10.
     */
    public List<Integer> getWarningSeconds() {
        if (warnings_s == null) {
            return Collections.emptyList();
        }
        return warnings_s;
    }

    /** The servers to restart. Empty if the key is missing, and then nothing is restarted. */
    public List<RestartSchedule> getServers() {
        if (servers == null) {
            return Collections.emptyList();
        }
        return servers;
    }

    /**
     * @throws IllegalArgumentException naming the first setting that is missing or invalid
     */
    public void validate() {
        for (Integer seconds : getWarningSeconds()) {
            if (seconds == null || seconds < 1) {
                throw new IllegalArgumentException(
                        "warnings_s must hold whole seconds of at least 1, has " + seconds);
            }
        }
        Set<String> listed = new HashSet<>();
        for (RestartSchedule server : getServers()) {
            if (server == null) {
                throw new IllegalArgumentException("servers must hold servers, has null");
            }
            server.validate();
            // add gives false when the set already holds the id
            if (!listed.add(server.getId())) {
                throw new IllegalArgumentException("servers lists " + server.getId() + " twice");
            }
        }
    }
}
