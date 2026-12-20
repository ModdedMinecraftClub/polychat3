package club.moddedminecraft.polychat3.server.modules.discord.applications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.google.gson.JsonObject;

/** One application: what a new one holds, what each change gives back, and how it is written to the file. */
class ApplicationTest {
    private static final String APPLICANT = "111111111111111111";
    private static final String STAFF = "222222222222222222";
    private static final String MESSAGE = "333333333333333333";

    private static Application pending() {
        return new Application(7, APPLICANT, "Steve", "a5", 1000);
    }

    /** Checks the five values no change may touch. */
    private static void assertSameApplicant(Application application) {
        assertEquals(7, application.getNumber());
        assertEquals(APPLICANT, application.getUser());
        assertEquals("Steve", application.getName());
        assertEquals("a5", application.getServer());
        assertEquals(1000, application.getAt());
    }

    @Test
    void aNewApplicationIsPending() {
        Application application = pending();
        assertSameApplicant(application);
        assertEquals(ApplicationStatus.PENDING, application.getStatus());
        assertNull(application.getDecidedBy());
        assertEquals(0, application.getDecidedAt());
        assertNull(application.getReason());
        assertEquals(PromotionState.NONE, application.getPromotion());
        assertNull(application.getStaffMessage());
    }

    @Test
    void approvingSaysWhoAndWhenAndWaitsForTheGameServer() {
        Application approved = pending().withStaffMessage(MESSAGE).approved(STAFF, 2000);
        assertSameApplicant(approved);
        assertEquals(ApplicationStatus.APPROVED, approved.getStatus());
        assertEquals(STAFF, approved.getDecidedBy());
        assertEquals(2000, approved.getDecidedAt());
        assertNull(approved.getReason());
        assertEquals(PromotionState.WAITING, approved.getPromotion());
        assertEquals(MESSAGE, approved.getStaffMessage());
    }

    @Test
    void rejectingSaysWhoWhenAndWhyAndPromotesNothing() {
        Application rejected = pending().withStaffMessage(MESSAGE).rejected(STAFF, 2000, "No screenshot");
        assertSameApplicant(rejected);
        assertEquals(ApplicationStatus.REJECTED, rejected.getStatus());
        assertEquals(STAFF, rejected.getDecidedBy());
        assertEquals(2000, rejected.getDecidedAt());
        assertEquals("No screenshot", rejected.getReason());
        assertEquals(PromotionState.NONE, rejected.getPromotion());
        assertEquals(MESSAGE, rejected.getStaffMessage());
    }

    @Test
    void thePromotionStateChangesAlone() {
        Application done = pending().withStaffMessage(MESSAGE).approved(STAFF, 2000).withPromotion(PromotionState.DONE);
        assertSameApplicant(done);
        assertEquals(ApplicationStatus.APPROVED, done.getStatus());
        assertEquals(STAFF, done.getDecidedBy());
        assertEquals(2000, done.getDecidedAt());
        assertEquals(PromotionState.DONE, done.getPromotion());
        assertEquals(MESSAGE, done.getStaffMessage());
    }

    @Test
    void theStaffMessageChangesAlone() {
        Application posted = pending().withStaffMessage(MESSAGE);
        assertSameApplicant(posted);
        assertEquals(ApplicationStatus.PENDING, posted.getStatus());
        assertEquals(PromotionState.NONE, posted.getPromotion());
        assertEquals(MESSAGE, posted.getStaffMessage());
    }

    @Test
    void aChangeLeavesTheApplicationItWasMadeFromAsItWas() {
        Application application = pending();
        assertNotSame(application, application.approved(STAFF, 2000));
        assertNotSame(application, application.rejected(STAFF, 2000, "No screenshot"));
        assertNotSame(application, application.withPromotion(PromotionState.DONE));
        assertNotSame(application, application.withStaffMessage(MESSAGE));
        assertEquals(ApplicationStatus.PENDING, application.getStatus());
        assertNull(application.getDecidedBy());
        assertEquals(PromotionState.NONE, application.getPromotion());
        assertNull(application.getStaffMessage());
    }

    @Test
    void theFileNamesEveryValueAndSpellsTheStatesInLowerCase() {
        Application rejected = pending().withStaffMessage(MESSAGE).rejected(STAFF, 2000, "No screenshot");
        JsonObject json = new Gson().toJsonTree(rejected).getAsJsonObject();
        assertEquals(7, json.get("number").getAsInt());
        assertEquals(APPLICANT, json.get("user").getAsString());
        assertEquals("Steve", json.get("name").getAsString());
        assertEquals("a5", json.get("server").getAsString());
        assertEquals(1000, json.get("at").getAsLong());
        assertEquals("rejected", json.get("status").getAsString());
        assertEquals(STAFF, json.get("decidedBy").getAsString());
        assertEquals(2000, json.get("decidedAt").getAsLong());
        assertEquals("No screenshot", json.get("reason").getAsString());
        assertEquals("none", json.get("promotion").getAsString());
        assertEquals(MESSAGE, json.get("staffMessage").getAsString());
        assertEquals(11, json.size());
    }

    @Test
    void anApplicationReadBackFromTheFileIsTheSame() {
        Gson gson = new Gson();
        Application approved = pending().withStaffMessage(MESSAGE).approved(STAFF, 2000);
        Application read = gson.fromJson(gson.toJson(approved), Application.class);
        assertSameApplicant(read);
        assertEquals(ApplicationStatus.APPROVED, read.getStatus());
        assertEquals(STAFF, read.getDecidedBy());
        assertEquals(2000, read.getDecidedAt());
        assertNull(read.getReason());
        assertEquals(PromotionState.WAITING, read.getPromotion());
        assertEquals(MESSAGE, read.getStaffMessage());
    }

    @Test
    void aFileEditedByHandCanLeaveValuesOut() {
        // Gson throws nothing for these, so the store has to refuse them when it loads the file
        Application read = new Gson().fromJson("{\"status\":\"pendign\",\"promotion\":\"\"}", Application.class);
        assertEquals(0, read.getNumber());
        assertNull(read.getUser());
        assertNull(read.getName());
        assertNull(read.getServer());
        assertNull(read.getStatus());
        assertNull(read.getPromotion());
    }
}
