package club.moddedminecraft.polychat3.server.modules.discord.applications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import club.moddedminecraft.polychat3.server.modules.discord.Colours;

import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.buttons.ButtonStyle;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.selections.SelectOption;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;

/** The texts about applications, character for character as Discord gets them. */
class ApplicationFormatsTest {
    private static final String APPLICANT = "111111111111111111";
    private static final String STAFF = "222222222222222222";

    private static Application pending() {
        return new Application(7, APPLICANT, "Steve_2", "a5", 1700000000L);
    }

    @Test
    void aPendingApplicationWaitsForADecision() {
        assertEquals("Waiting for a decision.", ApplicationFormats.decision(pending()));
    }

    @Test
    void anApprovedApplicationSaysWhoApprovedItAndWhen() {
        assertEquals("Approved by <@" + STAFF + "> <t:1700000500:R>.",
                ApplicationFormats.decision(pending().approved(STAFF, 1700000500L)));
    }

    @Test
    void aRejectedApplicationSaysWhoRejectedItWhenAndWhy() {
        assertEquals("Rejected by <@" + STAFF + "> <t:1700000500:R>: No screenshot",
                ApplicationFormats.decision(pending().rejected(STAFF, 1700000500L, "No screenshot")));
    }

    @Test
    void formattingInAReasonShowsAsTyped() {
        assertEquals("Rejected by <@" + STAFF + "> <t:1700000500:R>: \\*\\*wrong\\*\\* \\_server\\_",
                ApplicationFormats.decision(pending().rejected(STAFF, 1700000500L, "**wrong** _server_")));
    }

    /** The text of the staff post's embed. */
    private static String staffText(Application application, String serverName) {
        return ApplicationFormats.staffEmbed(application, serverName).getDescription();
    }

    @Test
    void theStaffPostsTitleIsTheNumberOfTheApplication() {
        assertEquals("Application 7", ApplicationFormats.staffEmbed(pending(), "All the Mods 5").getTitle());
    }

    @Test
    void theStaffPostsColourShowsWhereTheApplicationStands() {
        assertEquals(Colours.ORANGE, staffColour(pending()));
        assertEquals(Colours.GREEN, staffColour(pending().approved(STAFF, 1700000500L)));
        assertEquals(Colours.RED, staffColour(pending().rejected(STAFF, 1700000500L, "No screenshot")));
    }

    /** The colour of the staff post's embed. */
    private static int staffColour(Application application) {
        return ApplicationFormats.staffEmbed(application, "All the Mods 5").getColorRaw();
    }

    @Test
    void theStaffPostSaysWhoAppliedForWhichServerUnderWhichName() {
        assertEquals("<@" + APPLICANT + "> wants to join **All the Mods 5** as `Steve_2`.\n"
                + "Sent <t:1700000000:f>\n"
                + "Waiting for a decision.",
                staffText(pending(), "All the Mods 5"));
    }

    @Test
    void theStaffPostEndsWithTheDecision() {
        assertEquals("<@" + APPLICANT + "> wants to join **All the Mods 5** as `Steve_2`.\n"
                + "Sent <t:1700000000:f>\n"
                + "Rejected by <@" + STAFF + "> <t:1700000500:R>: No screenshot",
                staffText(pending().rejected(STAFF, 1700000500L, "No screenshot"), "All the Mods 5"));
    }

    @Test
    void formattingInAServersNameShowsAsTyped() {
        assertEquals("<@" + APPLICANT + "> wants to join **All\\_the\\_Mods \\*5\\*** as `Steve_2`.\n"
                + "Sent <t:1700000000:f>\n"
                + "Waiting for a decision.",
                staffText(pending(), "All_the_Mods *5*"));
    }

    @Test
    void aPendingOrRejectedApplicationHasNoPromotionLine() {
        assertEquals("", ApplicationFormats.promotion(pending()));
        assertEquals("", ApplicationFormats.promotion(pending().rejected(STAFF, 1700000500L, "No screenshot")));
    }

    @Test
    void thePromotionLineSaysHowFarTheGameServerHasGot() {
        Application approved = pending().approved(STAFF, 1700000500L);
        assertEquals("Waiting for the game server to run the promote command.",
                ApplicationFormats.promotion(approved));
        assertEquals("The promote command has been run successfully.",
                ApplicationFormats.promotion(approved.withPromotion(PromotionState.DONE)));
        assertEquals("The promote command failed on the game server.",
                ApplicationFormats.promotion(approved.withPromotion(PromotionState.FAILED)));
    }

    @Test
    void theStaffPostOfAnApprovedApplicationEndsWithThePromotionLine() {
        assertEquals("<@" + APPLICANT + "> wants to join **All the Mods 5** as `Steve_2`.\n"
                + "Sent <t:1700000000:f>\n"
                + "Approved by <@" + STAFF + "> <t:1700000500:R>.\n"
                + "Waiting for the game server to run the promote command.",
                staffText(pending().approved(STAFF, 1700000500L), "All the Mods 5"));
    }

    @Test
    void theApplyMessageShowsTheConfigsLinesOneUnderTheOther() {
        MessageCreateData message = ApplicationFormats.applyMessage(
                Arrays.asList("Apply to join a server.", "", "The screenshot must show your name."));
        assertEquals("Apply to join a server.\n\nThe screenshot must show your name.", message.getContent());
    }

    @Test
    void theApplyMessageWithoutTextSaysWhereToApply() {
        assertEquals(ApplicationFormats.NO_TEXT,
                ApplicationFormats.applyMessage(Collections.emptyList()).getContent());
        assertEquals(ApplicationFormats.NO_TEXT,
                ApplicationFormats.applyMessage(Arrays.asList("", "  ", "")).getContent());
    }

    @Test
    void theApplyMessageHasOneRowWithTheApplyButton() {
        MessageCreateData message = ApplicationFormats.applyMessage(Collections.singletonList("Apply here."));
        assertEquals(1, message.getComponents().size());
        List<Button> buttons = message.getComponents().get(0).asActionRow().getButtons();
        assertEquals(1, buttons.size());
        assertEquals(ApplicationFormats.APPLY_BUTTON, buttons.get(0).getCustomId());
        assertEquals("Apply", buttons.get(0).getLabel());
        assertEquals(ButtonStyle.PRIMARY, buttons.get(0).getStyle());
    }

    @Test
    void theApplyMessagePingsNobodyWhateverItsTextNames() {
        MessageCreateData message = ApplicationFormats.applyMessage(
                Collections.singletonList("@everyone apply here"));
        assertEquals("@everyone apply here", message.getContent());
        assertTrue(message.getAllowedMentions().isEmpty());
    }

    private static ApplicationServer server(String id, String name) {
        return new Gson().fromJson("{\"id\":\"" + id + "\",\"name\":\"" + name
                + "\",\"role_id\":\"333333333333333333\"}", ApplicationServer.class);
    }

    @Test
    void theFormAsksForTheNameTheServerAndAScreenshot() {
        Modal form = ApplicationFormats.applyForm(
                Arrays.asList(server("a5", "All the Mods 5"), server("gtnh", "GregTech New Horizons")));
        assertEquals(ApplicationFormats.APPLY_FORM, form.getId());
        assertEquals(3, form.getComponents().size());

        Label name = form.getComponents().get(0).asLabel();
        assertEquals(ApplicationFormats.NAME_FIELD, name.getChild().asTextInput().getCustomId());
        assertEquals(1, name.getChild().asTextInput().getMinLength());
        assertEquals(16, name.getChild().asTextInput().getMaxLength());
        assertTrue(name.getChild().asTextInput().isRequired());

        Label server = form.getComponents().get(1).asLabel();
        assertEquals(ApplicationFormats.SERVER_FIELD, server.getChild().asStringSelectMenu().getCustomId());
        assertEquals(1, server.getChild().asStringSelectMenu().getMinValues());
        assertEquals(1, server.getChild().asStringSelectMenu().getMaxValues());

        Label screenshot = form.getComponents().get(2).asLabel();
        assertEquals(ApplicationFormats.SCREENSHOT_FIELD,
                screenshot.getChild().asAttachmentUpload().getCustomId());
        assertEquals(1, screenshot.getChild().asAttachmentUpload().getMinValues());
        assertEquals(1, screenshot.getChild().asAttachmentUpload().getMaxValues());
        assertTrue(screenshot.getChild().asAttachmentUpload().isRequired());
    }

    @Test
    void theFormsPickListShowsEachServersNameAndGivesBackItsId() {
        Modal form = ApplicationFormats.applyForm(
                Arrays.asList(server("a5", "All the Mods 5"), server("gtnh", "GregTech New Horizons")));
        List<SelectOption> options = form.getComponents().get(1).asLabel().getChild().asStringSelectMenu()
                .getOptions();
        assertEquals(2, options.size());
        assertEquals("All the Mods 5", options.get(0).getLabel());
        assertEquals("a5", options.get(0).getValue());
        assertEquals("GregTech New Horizons", options.get(1).getLabel());
        assertEquals("gtnh", options.get(1).getValue());
    }

    @Test
    void theFormTakesAsManyServersAsTheConfigAllows() {
        List<ApplicationServer> servers = new java.util.ArrayList<>();
        for (int i = 0; i < ApplicationsConfig.MAX_SERVERS; i++) {
            servers.add(server("s" + i, "Server " + i));
        }
        assertEquals(ApplicationsConfig.MAX_SERVERS, ApplicationFormats.applyForm(servers).getComponents().get(1)
                .asLabel().getChild().asStringSelectMenu().getOptions().size());
        // A name as long as the config allows fits a choice of the pick list
        StringBuilder longest = new StringBuilder();
        for (int i = 0; i < ApplicationServer.MAX_NAME; i++) {
            longest.append('a');
        }
        ApplicationFormats.applyForm(Collections.singletonList(server("a5", longest.toString())));
    }

    @Test
    void aStaffPostHasAnApproveAndARejectButtonThatCarryItsNumber() {
        List<Button> buttons = ApplicationFormats.staffButtons(7).getButtons();
        assertEquals(2, buttons.size());
        assertEquals("applications:approve:7", buttons.get(0).getCustomId());
        assertEquals("Approve", buttons.get(0).getLabel());
        assertEquals(ButtonStyle.SUCCESS, buttons.get(0).getStyle());
        assertEquals("applications:reject:7", buttons.get(1).getCustomId());
        assertEquals("Reject", buttons.get(1).getLabel());
        assertEquals(ButtonStyle.DANGER, buttons.get(1).getStyle());
    }

    @Test
    void theRejectFormCarriesTheNumberAndAsksForAReasonOfOneLine() {
        Modal form = ApplicationFormats.rejectForm(7);
        assertEquals("applications:reason:7", form.getId());
        assertEquals(1, form.getComponents().size());
        Label reason = form.getComponents().get(0).asLabel();
        assertEquals(ApplicationFormats.REASON_FIELD, reason.getChild().asTextInput().getCustomId());
        assertEquals(1, reason.getChild().asTextInput().getMinLength());
        assertEquals(200, reason.getChild().asTextInput().getMaxLength());
        assertTrue(reason.getChild().asTextInput().isRequired());
    }

    @Test
    void theNumberIsReadBackOutOfAnId() {
        assertEquals(7, ApplicationFormats.number("applications:approve:7", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(7, ApplicationFormats.number("applications:reject:7", ApplicationFormats.REJECT_BUTTON));
        assertEquals(1234, ApplicationFormats.number("applications:reason:1234", ApplicationFormats.REJECT_FORM));
        assertEquals(999999999,
                ApplicationFormats.number("applications:approve:999999999", ApplicationFormats.APPROVE_BUTTON));
    }

    @Test
    void anIdThatIsNotThatKindOrHoldsNoNumberGivesNone() {
        assertEquals(-1, ApplicationFormats.number("applications:reject:7", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number(ApplicationFormats.APPLY_BUTTON, ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("some:other:button", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("applications:approve:", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("applications:approve:0", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("applications:approve:-7", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("applications:approve:07", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("applications:approve:7x", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1, ApplicationFormats.number("applications:approve:7 ", ApplicationFormats.APPROVE_BUTTON));
        assertEquals(-1,
                ApplicationFormats.number("applications:approve:99999999999999", ApplicationFormats.APPROVE_BUTTON));
    }

    @Test
    void theApplicantIsToldTheyWereApproved() {
        assertEquals("<@" + APPLICANT + "> Your application to join **All the Mods 5** was approved.",
                ApplicationFormats.result(pending().approved(STAFF, 1700000500L), "All the Mods 5"));
    }

    @Test
    void theApplicantIsToldWhyTheyWereRejectedWithFormattingShownAsTyped() {
        assertEquals("<@" + APPLICANT + "> Your application to join **All the Mods 5** was rejected: No screenshot",
                ApplicationFormats.result(pending().rejected(STAFF, 1700000500L, "No screenshot"),
                        "All the Mods 5"));
        assertEquals("<@" + APPLICANT + "> Your application to join **All\\_the\\_Mods** was rejected: "
                + "\\*\\*no\\*\\*",
                ApplicationFormats.result(pending().rejected(STAFF, 1700000500L, "**no**"), "All_the_Mods"));
    }

    @Test
    void theHiddenRepliesNameTheServerAsTypedInTheConfig() {
        assertEquals("You already have an application for All\\_the\\_Mods that staff have not decided yet.",
                ApplicationFormats.alreadyPending("All_the_Mods"));
        assertEquals("Your application for All the Mods 5 was sent to staff. You are told the result in "
                + "<#444444444444444444>.", ApplicationFormats.sent("All the Mods 5", "444444444444444444"));
        assertEquals("Application 7 is not waiting for a decision any more.", ApplicationFormats.alreadyDecided(7));
    }

    @Test
    void theReasonForAnApplicationThatWasNeverPostedIsOneTheStoreTakes() {
        assertTrue(club.moddedminecraft.polychat3.core.Protocol.REASON
                .matcher(ApplicationFormats.NOT_POSTED).matches());
    }

    @Test
    void theNoteAboutARoleFitsOneMessageAndShowsTheCauseAsTyped() {
        assertEquals("Application 7: the bot could not give them the Discord role. Give it by hand. "
                + "The role is \\*\\*higher\\*\\* than the bot's",
                ApplicationFormats.roleFailed(7, "The role is **higher** than the bot's"));
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 5000; i++) {
            huge.append('a');
        }
        assertTrue(ApplicationFormats.roleFailed(7, huge.toString()).length() <= 2000);
    }

    @Test
    void staffAreToldWhichApplicationWasClosedAtStart() {
        assertEquals("Application 7 of <@" + APPLICANT + "> (`Steve_2`, a5) was closed: the hub stopped before it "
                + "had finished posting it. If there is a post for it above, its buttons no longer work. They must "
                + "apply again.", ApplicationFormats.closedAtStart(pending()));
    }
}
