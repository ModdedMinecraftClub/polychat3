package club.moddedminecraft.polychat3.server.modules.discord.applications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The applications file: what the store records, what it refuses and what it reads back. */
class ApplicationStoreTest {
    private static final String STEVE = "111111111111111111";
    private static final String ALEX = "222222222222222222";
    private static final String MESSAGE = "444444444444444444";

    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("discord-applications.json");
    }

    /** A store that has read a file with this text. */
    private ApplicationStore load(String json) throws IOException {
        Files.write(file(), json.getBytes(StandardCharsets.UTF_8));
        ApplicationStore store = new ApplicationStore(file());
        store.load();
        return store;
    }

    /** A store with no file yet. */
    private ApplicationStore empty() throws IOException {
        ApplicationStore store = new ApplicationStore(file());
        store.load();
        return store;
    }

    /** A second store that reads what the first one saved, as the hub does after a restart. */
    private ApplicationStore reloaded() throws IOException {
        ApplicationStore store = new ApplicationStore(file());
        store.load();
        return store;
    }

    /** The file's text for these entries. */
    private static String json(String... entries) {
        return "{\"applications\":[" + String.join(",", entries) + "]}";
    }

    /** A pending application of Steve's for a5 with this number, as the file holds it. */
    private static String entry(int number) {
        return "{\"number\":" + number + ",\"user\":\"" + STEVE + "\",\"name\":\"Steve\",\"server\":\"a5\","
                + "\"at\":1000,\"status\":\"pending\",\"promotion\":\"none\"}";
    }

    /** The message load refuses this file with. */
    private String refusal(String json) throws IOException {
        Files.write(file(), json.getBytes(StandardCharsets.UTF_8));
        return assertThrows(IOException.class, new ApplicationStore(file())::load).getMessage();
    }

    @Test
    void aMissingFileMeansNobodyHasApplied() throws IOException {
        ApplicationStore store = empty();
        assertNull(store.get(1));
        assertNull(store.getApplyMessage());
        assertFalse(Files.exists(file()), "load must not create the file");
    }

    @Test
    void aNewApplicationIsPendingAndKeepsWhatItWasGiven() throws IOException {
        Application application = empty().add(STEVE, "Steve", "a5", 1000);
        assertEquals(1, application.getNumber());
        assertEquals(STEVE, application.getUser());
        assertEquals("Steve", application.getName());
        assertEquals("a5", application.getServer());
        assertEquals(1000, application.getAt());
        assertEquals(ApplicationStatus.PENDING, application.getStatus());
        assertEquals(PromotionState.NONE, application.getPromotion());
    }

    @Test
    void applicationsAreNumberedFromOneInTheOrderTheyCame() throws IOException {
        ApplicationStore store = empty();
        assertEquals(1, store.add(STEVE, "Steve", "a5", 1000).getNumber());
        assertEquals(2, store.add(ALEX, "Alex", "a5", 1001).getNumber());
        assertEquals(3, store.add(STEVE, "Steve", "gtnh", 1002).getNumber());
    }

    @Test
    void getGivesTheApplicationWithThatNumber() throws IOException {
        ApplicationStore store = empty();
        Application first = store.add(STEVE, "Steve", "a5", 1000);
        Application second = store.add(ALEX, "Alex", "a5", 1001);
        assertSame(first, store.get(1));
        assertSame(second, store.get(2));
    }

    @Test
    void getGivesNullForANumberNobodyHas() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        assertNull(store.get(0));
        assertNull(store.get(-1));
        assertNull(store.get(2));
    }

    @Test
    void aSecondPendingApplicationForTheSameServerIsRefused() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        assertNull(store.add(STEVE, "Steve", "a5", 2000));
        // A different Minecraft name does not get round it: the Discord user is who is applying
        assertNull(store.add(STEVE, "Steve2", "a5", 2000));
        assertNull(store.get(2), "nothing was added");
        assertNull(reloaded().get(2), "and nothing was saved");
    }

    @Test
    void theSameUserMayApplyForAnotherServerAndAnotherUserForTheSameOne() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        assertEquals(2, store.add(STEVE, "Steve", "gtnh", 1001).getNumber());
        assertEquals(3, store.add(ALEX, "Alex", "a5", 1002).getNumber());
    }

    @Test
    void anApplicationWithABadValueIsRefusedAndNotKept() throws IOException {
        ApplicationStore store = empty();
        assertThrows(IllegalArgumentException.class, () -> store.add("@everyone", "Steve", "a5", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.add(null, "Steve", "a5", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.add(STEVE, "Steve; op Steve", "a5", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.add(STEVE, null, "a5", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.add(STEVE, "Steve", "All the Mods", 1000));
        assertThrows(IllegalArgumentException.class, () -> store.add(STEVE, "Steve", null, 1000));
        assertNull(store.get(1));
        assertFalse(Files.exists(file()), "nothing was saved");
        assertEquals(1, store.add(STEVE, "Steve", "a5", 1000).getNumber(), "the number was not used up");
    }

    @Test
    void everyApplicationIsThereAfterARestart() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.add(ALEX, "Alex", "gtnh", 1001);

        ApplicationStore after = reloaded();
        assertEquals(STEVE, after.get(1).getUser());
        assertEquals("Steve", after.get(1).getName());
        assertEquals("a5", after.get(1).getServer());
        assertEquals(1000, after.get(1).getAt());
        assertEquals(ApplicationStatus.PENDING, after.get(1).getStatus());
        assertEquals(ALEX, after.get(2).getUser());
        assertEquals("gtnh", after.get(2).getServer());
        assertNull(after.get(3));
        assertEquals(3, after.add(STEVE, "Steve", "gtnh", 1002).getNumber(), "the numbers carry on");
        assertNull(after.add(STEVE, "Steve", "a5", 2000), "and a pending one still blocks a second");
    }

    @Test
    void theApplyMessageIsKeptAndSaved() throws IOException {
        ApplicationStore store = empty();
        store.setApplyMessage(MESSAGE);
        assertEquals(MESSAGE, store.getApplyMessage());
        assertEquals(MESSAGE, reloaded().getApplyMessage());
    }

    @Test
    void theApplyMessageAndTheApplicationsAreSavedTogether() throws IOException {
        ApplicationStore store = empty();
        store.setApplyMessage(MESSAGE);
        store.add(STEVE, "Steve", "a5", 1000);
        ApplicationStore after = reloaded();
        assertEquals(MESSAGE, after.getApplyMessage());
        assertEquals("Steve", after.get(1).getName());
    }

    @Test
    void aFileWithAnEmptyListIsRead() throws IOException {
        ApplicationStore store = load(json());
        assertNull(store.get(1));
        assertNull(store.getApplyMessage());
    }

    @Test
    void aFileThatIsNotTheStoresJsonIsRefused() throws IOException {
        assertTrue(refusal("{\"applications\":[").contains("is not valid JSON"));
        assertTrue(refusal("[]").contains("is not valid JSON"));
        assertTrue(refusal("").contains("has no list of applications"));
        assertTrue(refusal("{}").contains("has no list of applications"));
        assertTrue(refusal("{\"applyMessage\":\"" + MESSAGE + "\"}").contains("has no list of applications"));
    }

    @Test
    void anApplyMessageThatIsNotAnIdIsRefused() throws IOException {
        assertTrue(refusal("{\"applyMessage\":\"here\",\"applications\":[]}")
                .contains("has here as the Apply message, which is not an id"));
    }

    @Test
    void aNullEntryIsRefused() throws IOException {
        assertTrue(refusal(json(entry(1), "null")).contains("has null in its list"));
    }

    @Test
    void anEntryWhoseNumberIsNotItsPlaceIsRefused() throws IOException {
        assertTrue(refusal(json(entry(2))).contains("has number 2 where 1 belongs"));
        assertTrue(refusal(json(entry(0))).contains("has number 0 where 1 belongs"));
        assertTrue(refusal(json(entry(1), entry(1))).contains("has number 1 where 2 belongs"));
        assertTrue(refusal(json(entry(1), entry(3))).contains("has number 3 where 2 belongs"));
        // Gson reads a missing number as 0
        assertTrue(refusal(json(entry(1).replace("\"number\":1,", ""))).contains("has number 0 where 1 belongs"));
    }

    @Test
    void anEntryWithABadValueIsRefusedAndNamedByItsNumber() throws IOException {
        assertTrue(refusal(json(entry(1), entry(2).replace(STEVE, "@everyone")))
                .contains(", application 2: @everyone is not a Discord user id"));
        assertTrue(refusal(json(entry(1).replace("\"user\":\"" + STEVE + "\",", "")))
                .contains(", application 1: null is not a Discord user id"));
        assertTrue(refusal(json(entry(1).replace("\"name\":\"Steve\"", "\"name\":\"Steve; op Steve\"")))
                .contains(", application 1: Steve; op Steve is not a player name"));
        assertTrue(refusal(json(entry(1).replace("\"server\":\"a5\"", "\"server\":\"A5\"")))
                .contains(", application 1: A5 is not a server id"));
    }

    @Test
    void anEntryWithoutAStateTheStoreKnowsIsRefused() throws IOException {
        assertTrue(refusal(json(entry(1).replace("\"pending\"", "\"pendign\"")))
                .contains(", application 1: it has no valid status"));
        assertTrue(refusal(json(entry(1).replace("\"status\":\"pending\",", "")))
                .contains(", application 1: it has no valid status"));
        assertTrue(refusal(json(entry(1).replace(",\"promotion\":\"none\"", "")))
                .contains(", application 1: it has no valid promotion state"));
    }

    @Test
    void aDecidedEntryMustSayWhoDecidedAndARejectedOneWhy() throws IOException {
        assertTrue(refusal(json(entry(1).replace("\"pending\"", "\"approved\"")))
                .contains(", application 1: it doesn't say who decided it"));
        String rejected = entry(1).replace("\"pending\"", "\"rejected\",\"decidedBy\":\"" + ALEX + "\"");
        assertTrue(refusal(json(rejected)).contains(", application 1: it has no valid reason"));
        assertTrue(refusal(json(rejected.replace("}", ",\"reason\":\"@everyone look\"}")))
                .contains(", application 1: it has no valid reason"));

        ApplicationStore store = load(json(rejected.replace("}", ",\"reason\":\"No screenshot\"}")));
        assertEquals(ApplicationStatus.REJECTED, store.get(1).getStatus());
        assertEquals("No screenshot", store.get(1).getReason());
    }

    @Test
    void aStaffMessageThatIsNotAnIdIsRefused() throws IOException {
        assertTrue(refusal(json(entry(1).replace("}", ",\"staffMessage\":\"the post\"}")))
                .contains(", application 1: the post is not a message id"));
        assertEquals(MESSAGE,
                load(json(entry(1).replace("}", ",\"staffMessage\":\"" + MESSAGE + "\"}"))).get(1).getStaffMessage());
    }

    @Test
    void aFileThatIsRefusedLeavesTheStoreEmpty() throws IOException {
        Files.write(file(), json(entry(1), entry(1)).getBytes(StandardCharsets.UTF_8));
        ApplicationStore store = new ApplicationStore(file());
        assertThrows(IOException.class, store::load);
        assertNull(store.getApplyMessage());
    }

    @Test
    void approvingSwapsInTheApprovedApplicationAndSaves() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        Application approved = store.approve(1, ALEX, 2000);
        assertEquals(ApplicationStatus.APPROVED, approved.getStatus());
        assertEquals(ALEX, approved.getDecidedBy());
        assertEquals(2000, approved.getDecidedAt());
        assertEquals(PromotionState.WAITING, approved.getPromotion());
        assertSame(approved, store.get(1));

        Application after = reloaded().get(1);
        assertEquals(ApplicationStatus.APPROVED, after.getStatus());
        assertEquals(ALEX, after.getDecidedBy());
        assertEquals(PromotionState.WAITING, after.getPromotion());
    }

    @Test
    void rejectingSwapsInTheRejectedApplicationAndSaves() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        Application rejected = store.reject(1, ALEX, 2000, "No screenshot");
        assertEquals(ApplicationStatus.REJECTED, rejected.getStatus());
        assertEquals(ALEX, rejected.getDecidedBy());
        assertEquals(2000, rejected.getDecidedAt());
        assertEquals("No screenshot", rejected.getReason());
        assertEquals(PromotionState.NONE, rejected.getPromotion());
        assertSame(rejected, store.get(1));

        Application after = reloaded().get(1);
        assertEquals(ApplicationStatus.REJECTED, after.getStatus());
        assertEquals("No screenshot", after.getReason());
    }

    @Test
    void onlyTheFirstDecisionCounts() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.add(ALEX, "Alex", "a5", 1001);
        Application approved = store.approve(1, ALEX, 2000);
        assertNull(store.approve(1, STEVE, 3000), "a second click on Approve");
        assertNull(store.reject(1, STEVE, 3000, "Too late"));
        assertSame(approved, store.get(1));

        Application rejected = store.reject(2, STEVE, 2000, "No screenshot");
        assertNull(store.reject(2, ALEX, 3000, "Again"));
        assertNull(store.approve(2, ALEX, 3000));
        assertSame(rejected, store.get(2));
    }

    @Test
    void aNumberNobodyHasIsNotDecided() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        assertNull(store.approve(2, ALEX, 2000));
        assertNull(store.approve(0, ALEX, 2000));
        assertNull(store.reject(2, ALEX, 2000, "No screenshot"));
        assertNull(store.setStaffMessage(2, MESSAGE));
        assertNull(store.setPromotion(2, PromotionState.DONE));
    }

    @Test
    void aDecisionWithABadValueIsRefusedAndTheApplicationStaysPending() throws IOException {
        ApplicationStore store = empty();
        Application pending = store.add(STEVE, "Steve", "a5", 1000);
        assertThrows(IllegalArgumentException.class, () -> store.approve(1, "a moderator", 2000));
        assertThrows(IllegalArgumentException.class, () -> store.approve(1, null, 2000));
        assertThrows(IllegalArgumentException.class, () -> store.reject(1, null, 2000, "No screenshot"));
        assertThrows(IllegalArgumentException.class, () -> store.reject(1, ALEX, 2000, null));
        assertThrows(IllegalArgumentException.class, () -> store.reject(1, ALEX, 2000, ""));
        assertThrows(IllegalArgumentException.class, () -> store.reject(1, ALEX, 2000, "@everyone look"));
        assertThrows(IllegalArgumentException.class, () -> store.reject(1, ALEX, 2000, "two\nlines"));
        assertSame(pending, store.get(1));
        assertEquals(ApplicationStatus.PENDING, reloaded().get(1).getStatus());
    }

    @Test
    void afterADecisionTheUserMayApplyForThatServerAgain() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.reject(1, ALEX, 2000, "No screenshot");
        assertEquals(2, store.add(STEVE, "Steve", "a5", 3000).getNumber());
        store.approve(2, ALEX, 4000);
        assertEquals(3, store.add(STEVE, "Steve", "a5", 5000).getNumber());
    }

    @Test
    void theStaffMessageIsKeptWhateverTheStatusAndSaved() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        Application posted = store.setStaffMessage(1, MESSAGE);
        assertEquals(MESSAGE, posted.getStaffMessage());
        assertEquals(ApplicationStatus.PENDING, posted.getStatus());
        assertSame(posted, store.get(1));
        assertEquals(MESSAGE, store.approve(1, ALEX, 2000).getStaffMessage(), "a decision keeps it");
        assertEquals(MESSAGE, reloaded().get(1).getStaffMessage());

        assertThrows(IllegalArgumentException.class, () -> store.setStaffMessage(1, "the post"));
        assertEquals(MESSAGE, store.get(1).getStaffMessage());
    }

    @Test
    void thePromotionStateOfAnApprovedApplicationIsKeptAndSaved() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.approve(1, ALEX, 2000);
        Application done = store.setPromotion(1, PromotionState.DONE);
        assertEquals(PromotionState.DONE, done.getPromotion());
        assertEquals(ApplicationStatus.APPROVED, done.getStatus());
        assertSame(done, store.get(1));
        assertEquals(PromotionState.DONE, reloaded().get(1).getPromotion());

        assertThrows(IllegalArgumentException.class, () -> store.setPromotion(1, null));
        assertEquals(PromotionState.DONE, store.get(1).getPromotion());
    }

    @Test
    void onlyAnApprovedApplicationHasAPromotion() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        assertNull(store.setPromotion(1, PromotionState.WAITING), "still pending");
        store.reject(1, ALEX, 2000, "No screenshot");
        assertNull(store.setPromotion(1, PromotionState.WAITING), "rejected");
        assertEquals(PromotionState.NONE, store.get(1).getPromotion());
    }

    @Test
    void waitingListsTheApprovedApplicationsAServerHasNotPromotedYet() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.add(ALEX, "Alex", "a5", 1001);
        store.add(STEVE, "Steve", "gtnh", 1002);
        assertTrue(store.waiting("a5").isEmpty(), "pending ones wait for staff, not for the server");

        Application alex = store.approve(2, STEVE, 2000);
        Application steve = store.approve(1, ALEX, 2001);
        store.approve(3, ALEX, 2002);
        assertEquals(Arrays.asList(steve, alex), store.waiting("a5"), "the oldest application first");
        assertEquals(1, store.waiting("gtnh").size());
        assertTrue(store.waiting("e2").isEmpty());
    }

    @Test
    void anApplicationStopsWaitingOnceItsPromotionIsDoneOrFailed() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.add(ALEX, "Alex", "a5", 1001);
        store.approve(1, ALEX, 2000);
        Application alex = store.approve(2, STEVE, 2001);
        store.setPromotion(1, PromotionState.DONE);
        assertEquals(Collections.singletonList(alex), store.waiting("a5"));
        store.setPromotion(2, PromotionState.FAILED);
        assertTrue(store.waiting("a5").isEmpty());
    }

    @Test
    void aRejectedApplicationNeverWaits() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.reject(1, ALEX, 2000, "No screenshot");
        assertTrue(store.waiting("a5").isEmpty());
    }

    @Test
    void theWaitingOnesAreStillWaitingAfterARestart() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.approve(1, ALEX, 2000);
        assertEquals(1, reloaded().waiting("a5").size());
        assertEquals("Steve", reloaded().waiting("a5").get(0).getName());
    }

    @Test
    void waitingGivesACopyOfItsList() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.approve(1, ALEX, 2000);
        store.waiting("a5").clear();
        assertEquals(1, store.waiting("a5").size());
    }

    @Test
    void unpostedListsThePendingApplicationsWithoutAStaffMessage() throws IOException {
        ApplicationStore store = empty();
        Application first = store.add(STEVE, "Steve", "a5", 1000);
        store.add(ALEX, "Alex", "a5", 1001);
        Application third = store.add(STEVE, "Steve", "gtnh", 1002);
        store.setStaffMessage(2, MESSAGE);
        assertEquals(Arrays.asList(first, third), store.unposted());
    }

    @Test
    void aDecidedApplicationIsNeverUnposted() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        store.add(ALEX, "Alex", "a5", 1001);
        store.reject(1, ALEX, 2000, "No screenshot");
        store.approve(2, STEVE, 2000);
        assertTrue(store.unposted().isEmpty());
    }

    @Test
    void closingAnUnpostedApplicationLetsTheApplicantApplyAgain() throws IOException {
        ApplicationStore store = empty();
        store.add(STEVE, "Steve", "a5", 1000);
        assertNull(store.add(STEVE, "Steve", "a5", 1500), "blocked while it is pending");
        for (Application lost : reloaded().unposted()) {
            store.reject(lost.getNumber(), ALEX, 2000, ApplicationFormats.NOT_POSTED);
        }
        assertTrue(store.unposted().isEmpty());
        assertEquals(2, store.add(STEVE, "Steve", "a5", 3000).getNumber());
    }
}
