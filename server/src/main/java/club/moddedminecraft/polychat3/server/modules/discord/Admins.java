package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.List;

/** Who may run the commands that change a game server, such as /restart and /exec. */
final class Admins {
    private Admins() {
    }

    /**
     * @param adminRoleIds the role ids from config's admin_role_ids.
     * @param memberRoleIds the ids of the roles the person who ran the command has.
     * @return true if the person has at least one admin role. Always false when no admin role is configured, so a
     *         hub with an empty list lets nobody in.
     */
    static boolean isAdmin(List<String> adminRoleIds, List<String> memberRoleIds) {
        for (String role : memberRoleIds) {
            if (adminRoleIds.contains(role)) {
                return true;
            }

        }
        return false;
    }
}