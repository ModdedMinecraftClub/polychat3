package club.moddedminecraft.polychat3.server.modules.discord.applications;

import java.util.Collections;
import java.util.List;

import club.moddedminecraft.polychat3.server.modules.discord.Colours;
import club.moddedminecraft.polychat3.server.modules.discord.DiscordFormats;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.attachmentupload.AttachmentUpload;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.label.Label;
import net.dv8tion.jda.api.components.selections.StringSelectMenu;
import net.dv8tion.jda.api.components.textinput.TextInput;
import net.dv8tion.jda.api.components.textinput.TextInputStyle;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.modals.Modal;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;

/**
 * What the bot writes about applications: the message with the Apply button, the form that button opens, the staff
 * channel's post and what it says about a decision.
 */
final class ApplicationFormats {
    /** The id of the Apply button. Discord sends it back to the bot with every click on the button. */
    static final String APPLY_BUTTON = "applications:apply";
    /** What the message with the Apply button says when the config gives it no text. */
    static final String NO_TEXT = "Apply here to join a game server.";
    /** The id of the form the Apply button opens. Discord sends it back to the bot when the form is sent in. */
    static final String APPLY_FORM = "applications:form";
    /** The id of the form's field for the Minecraft name. */
    static final String NAME_FIELD = "name";
    /** The id of the form's pick list of game servers. */
    static final String SERVER_FIELD = "server";
    /** The id of the form's field for the screenshot. */
    static final String SCREENSHOT_FIELD = "screenshot";
    /** What the id of an Approve button starts with; the application's number follows. */
    static final String APPROVE_BUTTON = "applications:approve:";
    /** What the id of a Reject button starts with; the application's number follows. */
    static final String REJECT_BUTTON = "applications:reject:";
    /** What the id of the form that asks why an application is rejected starts with; the number follows. */
    static final String REJECT_FORM = "applications:reason:";
    /** The id of that form's field for the reason. */
    static final String REASON_FIELD = "reason";
    /**
     * The reason recorded for an application the bot could not post in the staff channel. Staff never saw it, so
     * it is closed for the applicant to apply again.
     */
    static final String NOT_POSTED = "The bot could not post it in the staff channel";

    private ApplicationFormats() {
    }

    /**
     * The message with the Apply button: the config's lines of text, one under the other, and the button under
     * them. With no text it says {@link #NO_TEXT}. It pings nobody.
     *
     * @param text the lines from "text" under "applications", already checked to fit in one message.
     */
    static MessageCreateData applyMessage(List<String> text) {
        String content = String.join("\n", text);
        if (content.trim().isEmpty()) {
            content = NO_TEXT;
        }
        // The text may name a role or a person, but posting it must ping nobody
        return new MessageCreateBuilder().setContent(content)
                .setAllowedMentions(Collections.emptySet())
                .setComponents(ActionRow.of(Button.primary(APPLY_BUTTON, "Apply")))
                .build();
    }

    /**
     * The form the Apply button opens: the applicant's Minecraft name, a pick list of the game servers and one
     * screenshot. Discord makes the applicant fill in all three, but what comes back is checked again, since the
     * limits on a form are only enforced by the applicant's own Discord.
     *
     * @param servers the servers from "servers" under "applications", at least 1 and at most 25, in the order to
     *        list them.
     */
    static Modal applyForm(List<ApplicationServer> servers) {
        StringSelectMenu.Builder menu = StringSelectMenu.create(SERVER_FIELD);
        for (ApplicationServer server : servers) {
            // What the applicant reads, then what the bot gets back
            menu.addOption(server.getName(), server.getId());
        }
        return Modal.create(APPLY_FORM, "Apply to join a server")
                .addComponents(
                        Label.of("Your Minecraft name",
                                TextInput.create(NAME_FIELD, TextInputStyle.SHORT).setRequiredRange(1, 16).build()),
                        Label.of("Server", menu.build()),
                        Label.of("Screenshot", "One image, as the message with the Apply button asks",
                                AttachmentUpload.of(SCREENSHOT_FIELD)))
                .build();
    }

    /**
     * The row under a staff post: the Approve and the Reject button. Their ids carry the application's number,
     * so a click still finds its application after the hub has restarted.
     */
    static ActionRow staffButtons(int number) {
        return ActionRow.of(Button.success(APPROVE_BUTTON + number, "Approve"),
                Button.danger(REJECT_BUTTON + number, "Reject"));
    }

    /**
     * The form the Reject button opens, which asks for the reason. The applicant is shown it.
     *
     * @param number the application's number.
     */
    static Modal rejectForm(int number) {
        return Modal.create(REJECT_FORM + number, "Reject application " + number)
                .addComponents(Label.of("Reason", "One line. The applicant sees it",
                        TextInput.create(REASON_FIELD, TextInputStyle.SHORT).setRequiredRange(1, 200).build()))
                .build();
    }

    /**
     * Reads an application's number out of the id of a button or a form.
     *
     * @param id the id Discord sent back.
     * @param prefix what the id must start with, such as {@link #APPROVE_BUTTON}.
     * @return the number after the prefix, or -1 when the id doesn't start with it or no number from 1 follows.
     */
    static int number(String id, String prefix) {
        if (!id.startsWith(prefix)) {
            return -1;
        }
        String digits = id.substring(prefix.length());
        // Nine digits can't overflow an int, and nobody gets that many applications
        if (!digits.matches("[1-9][0-9]{0,8}")) {
            return -1;
        }
        return Integer.parseInt(digits);
    }

    /** The reply when the form came back without exactly one server from the config's list. */
    static String notAServer() {
        return "Pick one server from the list.";
    }

    /** The reply when the form came back without exactly one file. */
    static String oneScreenshot() {
        return "Attach one screenshot.";
    }

    /** The reply when the form's file is not an image. */
    static String notAnImage() {
        return "The screenshot must be an image, such as a PNG or a JPEG.";
    }

    /**
     * The reply when the form's file is larger than the bot may post.
     *
     * @param limit the largest file the bot may post in this Discord server, in bytes.
     */
    static String tooLarge(long limit) {
        return "That screenshot is too large. The limit here is " + limit / (1024 * 1024) + " MB.";
    }

    /** The reply when the bot could not fetch the form's file from Discord. */
    static String notFetched() {
        return "The screenshot could not be read. Apply again.";
    }

    /**
     * The reply when the applicant already has an application for that server which staff have not decided.
     *
     * @param serverName the name config gives the game server.
     */
    static String alreadyPending(String serverName) {
        return "You already have an application for " + DiscordFormats.plain(serverName)
                + " that staff have not decided yet.";
    }

    /**
     * The reply once an application is in the staff channel.
     *
     * @param serverName the name config gives the game server.
     * @param results the id of the channel where the applicant is told the result.
     */
    static String sent(String serverName, String results) {
        return "Your application for " + DiscordFormats.plain(serverName)
                + " was sent to staff. You are told the result in <#" + results + ">.";
    }

    /** The reply when the bot could not post the application in the staff channel. */
    static String notPosted() {
        return "Your application could not be passed on to staff. Apply again, and tell staff if it keeps failing.";
    }

    /** The reply to someone who clicks Approve or Reject and is not staff. */
    static String notStaff() {
        return "Only staff may decide applications.";
    }

    /** The reply to a click on Approve or Reject, or a reason sent in, when the application is not pending. */
    static String alreadyDecided(int number) {
        return "Application " + number + " is not waiting for a decision any more.";
    }

    /**
     * The reply to a click on Approve when the config in use no longer lists the application's game server, so the
     * bot can't tell which role to give.
     *
     * @param server the game server's id.
     */
    static String serverGone(String server) {
        return "The config no longer lists the server " + DiscordFormats.plain(server)
                + ", so the bot can't tell which role to give. Reject it, or put the server back and /reload.";
    }

    /**
     * What the applicant is told in the results channel, such as
     * {@code <@42> Your application to join **All the Mods 5** was approved.} or
     * {@code <@42> Your application to join **All the Mods 5** was rejected: No screenshot}. Whoever posts it
     * allows the mention of that one person, and no other.
     *
     * @param application the application, approved or rejected.
     * @param serverName the name config gives its game server.
     */
    static String result(Application application, String serverName) {
        String start = "<@" + application.getUser() + "> Your application to join **"
                + DiscordFormats.plain(serverName) + "** was ";
        if (application.getStatus() == ApplicationStatus.APPROVED) {
            return start + "approved.";
        }
        return start + "rejected: " + DiscordFormats.plain(application.getReason());
    }

    /**
     * The note under a staff post when the bot could not give the approved applicant their role. Staff then give
     * it by hand; the promotion in game is tried all the same.
     *
     * @param number the application's number.
     * @param why what went wrong, as JDA or Discord put it.
     */
    static String roleFailed(int number, String why) {
        return DiscordFormats.fit("Application " + number + ": the bot could not give them the Discord role. "
                + "Give it by hand. " + DiscordFormats.plain(why), DiscordFormats.MESSAGE_LIMIT);
    }

    /**
     * The line staff get when the hub, at its start, closes an application it had recorded but not finished
     * posting. It names the applicant with {@code <@id>}, so whoever posts it must allow no mentions.
     */
    static String closedAtStart(Application application) {
        return "Application " + application.getNumber() + " of <@" + application.getUser() + "> (`"
                + application.getName() + "`, " + DiscordFormats.plain(application.getServer())
                + ") was closed: the hub stopped before it had finished posting it. If there is a post for it "
                + "above, its buttons no longer work. They must apply again.";
    }

    /**
     * The staff channel's post about an application, as an embed: its number, who applied, for which server and
     * under which Minecraft name, when, and where it stands, with a bar coloured by {@link #staffColour}. Such as:
     *
     * <pre>
     * Application 7
     * &lt;@42&gt; wants to join **All the Mods 5** as `Steve`.
     * Sent &lt;t:1700000000:f&gt;
     * Waiting for a decision.
     * </pre>
     *
     * <p>An approved one has a line more, which says how far its promotion has got.
     *
     * @param application the application as it stands now.
     * @param serverName the name config gives its game server.
     */
    static MessageEmbed staffEmbed(Application application, String serverName) {
        return new EmbedBuilder().setTitle("Application " + application.getNumber()).setColor(staffColour(application))
                .setDescription(staffText(application, serverName)).build();
    }

    /** The colour of a staff post: orange while the application waits, green once approved, red once rejected. */
    static int staffColour(Application application) {
        switch (application.getStatus()) {
            case PENDING:
                return Colours.ORANGE;
            case APPROVED:
                return Colours.GREEN;
            case REJECTED:
                return Colours.RED;
        }

        // The store never holds an application without a status, so this is not reached
        throw new IllegalStateException("application " + application.getNumber() + " has no status");
    }

    /** What the staff post says under its number: who applied for what, when, and where the application stands. */
    private static String staffText(Application application, String serverName) {
        // The Minecraft name holds only letters, digits and _, so it needs no escaping inside the code span
        String post = "<@" + application.getUser() + "> wants to join **" + DiscordFormats.plain(serverName) + "** as `"
                + application.getName() + "`.\n"
                + "Sent <t:" + application.getAt() + ":f>\n"
                + decision(application);
        String promotion = promotion(application);
        return promotion.isEmpty() ? post : post + "\n" + promotion;
    }

    /**
     * The line of the staff post that says where an application stands: {@code Waiting for a decision.}, then
     * {@code Approved by <@42> <t:1700000500:R>.} or {@code Rejected by <@42> <t:1700000500:R>: No screenshot}.
     * Discord shows the part in pointed brackets as the staff member's name and the next as "5 minutes ago".
     */
    static String decision(Application application) {
        switch (application.getStatus()) {
            case PENDING:
                return "Waiting for a decision.";
            case APPROVED:
                return "Approved by <@" + application.getDecidedBy() + "> <t:" + application.getDecidedAt() + ":R>.";
            case REJECTED:
                // Only the reason was typed by a person
                return "Rejected by <@" + application.getDecidedBy() + "> <t:" + application.getDecidedAt() + ":R>: "
                        + DiscordFormats.plain(application.getReason());
        }

        // The store never holds an application without a status, so this is not reached
        throw new IllegalStateException("application " + application.getNumber() + " has no status");
    }

    /**
     * The line of the staff post that says how far the promote command of an approved application has got on its
     * game server. Empty text when there is nothing to run, and the staff post then has no such line.
     */
    static String promotion(Application application) {
        switch (application.getPromotion()) {
            case NONE:
                return "";
            case WAITING:
                return "Waiting for the game server to run the promote command.";
            case DONE:
                return "The promote command has been run successfully.";
            case FAILED:
                return "The promote command failed on the game server.";
        }

        // The store never holds an application without a promotion state, so this is not reached
        throw new IllegalStateException("application " + application.getNumber() + " has no promotion state");
    }
}
