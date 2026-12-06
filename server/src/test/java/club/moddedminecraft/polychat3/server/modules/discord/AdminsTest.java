package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

/** Who counts as an admin or a moderator, and above all who doesn't. */
class AdminsTest {
    private static final String STAFF = "111111111111111111";
    private static final String OWNER = "222222222222222222";
    private static final String MEMBER = "333333333333333333";

    private static final String HELPER = "444444444444444444";

    private static final List<String> ADMIN_ROLES = Arrays.asList(STAFF, OWNER);
    private static final List<String> MODERATOR_ROLES = Collections.singletonList(HELPER);

    @Test
    void someoneWithAnAdminRoleIsAnAdmin() {
        assertTrue(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList(STAFF)));
        assertTrue(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList(OWNER)));
    }

    @Test
    void oneAdminRoleAmongOthersIsEnough() {
        assertTrue(Admins.isAdmin(ADMIN_ROLES, Arrays.asList(MEMBER, OWNER)));
        assertTrue(Admins.isAdmin(ADMIN_ROLES, Arrays.asList(STAFF, MEMBER)));
    }

    @Test
    void someoneWithOnlyOtherRolesIsNot() {
        assertFalse(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList(MEMBER)));
    }

    @Test
    void someoneWithNoRolesIsNot() {
        assertFalse(Admins.isAdmin(ADMIN_ROLES, Collections.emptyList()));
    }

    @Test
    void nobodyIsAnAdminWhenNoAdminRoleIsConfigured() {
        assertFalse(Admins.isAdmin(Collections.emptyList(), Collections.emptyList()));
        assertFalse(Admins.isAdmin(Collections.emptyList(), Arrays.asList(STAFF, OWNER, MEMBER)));
    }

    @Test
    void aRoleIdMustMatchExactly() {
        // A longer or shorter id that merely contains an admin id is a different role
        assertFalse(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList(STAFF + "1")));
        assertFalse(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList(STAFF.substring(1))));
        assertFalse(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList("")));
    }

    @Test
    void someoneWithAModeratorRoleIsAModerator() {
        assertTrue(Admins.isModerator(ADMIN_ROLES, MODERATOR_ROLES, Collections.singletonList(HELPER)));
        assertTrue(Admins.isModerator(ADMIN_ROLES, MODERATOR_ROLES, Arrays.asList(MEMBER, HELPER)));
    }

    @Test
    void anAdminIsAModeratorWithoutAModeratorRole() {
        assertTrue(Admins.isModerator(ADMIN_ROLES, MODERATOR_ROLES, Collections.singletonList(OWNER)));
        assertTrue(Admins.isModerator(ADMIN_ROLES, Collections.emptyList(), Collections.singletonList(STAFF)));
    }

    @Test
    void aModeratorIsNotAnAdmin() {
        assertFalse(Admins.isAdmin(ADMIN_ROLES, Collections.singletonList(HELPER)));
    }

    @Test
    void someoneWithOnlyOtherRolesIsNoModerator() {
        assertFalse(Admins.isModerator(ADMIN_ROLES, MODERATOR_ROLES, Collections.singletonList(MEMBER)));
        assertFalse(Admins.isModerator(ADMIN_ROLES, MODERATOR_ROLES, Collections.emptyList()));
    }

    @Test
    void nobodyIsAModeratorWhenNoRoleIsConfigured() {
        assertFalse(Admins.isModerator(Collections.emptyList(), Collections.emptyList(),
                Arrays.asList(STAFF, OWNER, MEMBER, HELPER)));
    }
}
