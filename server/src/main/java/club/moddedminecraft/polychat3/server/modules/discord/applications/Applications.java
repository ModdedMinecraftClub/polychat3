package club.moddedminecraft.polychat3.server.modules.discord.applications;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.Protocol;
import club.moddedminecraft.polychat3.server.module.ModuleContext;
import club.moddedminecraft.polychat3.server.modules.discord.DiscordFormats;
import club.moddedminecraft.polychat3.server.modules.discord.ModerationFormats;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.modals.ModalMapping;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.utils.FileUpload;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import net.dv8tion.jda.api.utils.messages.MessageEditData;

/**
 * Applications in Discord: the message with the Apply button, the form it opens, the staff channel's posts with
 * their Approve and Reject buttons, the channel where applicants hear the result, and the promotion of an approved
 * applicant on their game server. JDA calls the on... methods on its own threads; the hub calls
 * {@link #serverStarted} and answers a promote command on the hub thread. What they share is the
 * {@link ApplicationStore}, which takes one thread at a time.
 */
public final class Applications extends ListenerAdapter {
    private static final Logger LOG = LoggerFactory.getLogger(Applications.class);
    /** The name of the promote command, under which a game server's own config can replace it. */
    private static final String PROMOTE = "promote";
    /**
     * Set as the text of a staff post at every edit. Posts were plain text before they were embeds, and an edit
     * would leave that old text standing above the embed.
     */
    private static final String NO_CONTENT = "";

    /** The channel that holds the message with the Apply button. */
    private final TextChannel applyChannel;
    /** The channel where applicants are told whether they were approved. May be the apply channel. */
    private final TextChannel resultsChannel;
    /** The channel where each application is posted for staff. */
    private final TextChannel staffChannel;
    private final ApplicationStore store;
    private final ModuleContext context;
    /** Answers whether someone in the Discord server may decide applications, by the config in use. */
    private final Predicate<Member> staff;
    /** The bot's own Discord user id, recorded as who closed an application the bot could not post. */
    private final String self;
    /** The numbers of the applications whose promote command is with a game server now, so none is sent twice. */
    private final Set<Integer> promoting = ConcurrentHashMap.newKeySet();
    /**
     * The "applications" object in use: the one the hub started with, then the one of the last /reload. Volatile:
     * the hub thread swaps it while JDA's threads read it.
     */
    private volatile ApplicationsConfig config;

    /**
     * Finds the three channels, checks that the bot may do there what applications need, shows the message with
     * the Apply button, and closes the applications that were recorded but never reached the staff channel. It
     * waits for Discord's answers, so it is only for startup.
     *
     * @param jda the bot, already logged in.
     * @param config the "applications" object, switched on and already validated.
     * @param store the applications file, already loaded.
     * @param context the hub, for the promote command.
     * @param staff answers whether someone may decide applications; null as its argument means "nobody we know".
     * @throws IllegalArgumentException if the bot can't see one of the channels or lacks a permission, naming
     *         what is missing.
     * @throws RuntimeException if Discord refuses the message with the Apply button.
     */
    public Applications(JDA jda, ApplicationsConfig config, ApplicationStore store, ModuleContext context,
            Predicate<Member> staff) {
        applyChannel = channel(jda, "apply_channel_id", config.getApplyChannelId());
        resultsChannel = channel(jda, "results_channel_id", config.getResultsChannelId());
        staffChannel = channel(jda, "staff_channel_id", config.getStaffChannelId());
        // The staff post carries the applicant's screenshot, and what goes wrong later is posted as a reply to it,
        // which Discord only allows with Read Message History. Without Embed Links the post would show nothing
        if (!staffChannel.getGuild().getSelfMember().hasPermission(staffChannel, Permission.MESSAGE_ATTACH_FILES,
                Permission.MESSAGE_EMBED_LINKS, Permission.MESSAGE_HISTORY)) {
            throw new IllegalArgumentException("the bot needs Attach Files, Embed Links and Read Message History in #"
                    + staffChannel.getName());
        }
        // An approved applicant gets their server's role
        if (!staffChannel.getGuild().getSelfMember().hasPermission(Permission.MANAGE_ROLES)) {
            throw new IllegalArgumentException("the bot needs Manage Roles for applications");
        }
        this.store = store;
        this.context = context;
        this.staff = staff;
        this.config = config;
        self = jda.getSelfUser().getId();
        showApplyMessage(ApplicationFormats.applyMessage(config.getText()));
        // The hub stopped between recording these and posting them; the form's file is gone by now
        for (Application lost : store.unposted()) {
            LOG.warn("Application {} of Discord user {} never reached the staff channel; closing it",
                    lost.getNumber(), lost.getUser());
            store.reject(lost.getNumber(), self, now(), ApplicationFormats.NOT_POSTED);
            // The post itself may have got through just before the hub stopped, with buttons that now do nothing
            staffChannel.sendMessage(ApplicationFormats.closedAtStart(lost)).queue(null,
                    failure -> LOG.warn("Can't tell staff that application {} was closed: {}", lost.getNumber(),
                            failure.toString()));
        }
        LOG.info("Applications: the Apply button is in #{}, results go to #{}, staff decide in #{}",
                applyChannel.getName(), resultsChannel.getName(), staffChannel.getName());
    }

    /**
     * Uses a config a /reload read from now on: its servers, its promote command and its text, which the message
     * with the Apply button then shows. Its channels wait for a restart of the hub. Called on the hub thread;
     * returns at once.
     *
     * @param loaded the "applications" object, switched on and already validated.
     */
    public void reload(ApplicationsConfig loaded) {
        boolean newText = !loaded.getText().equals(config.getText());
        config = loaded;
        if (newText) {
            updateApplyMessage(ApplicationFormats.applyMessage(loaded.getText()));
        }
    }

    /**
     * Moves the message with the Apply button back to the bottom of its channel when something was posted under it.
     * Discord can't move a message, so a new one is posted and then the old one is deleted; in that order, so the
     * channel is never without the button. Run by a timer on the hub thread; returns at once.
     */
    public void keepApplyMessageLast() {
        String old = store.getApplyMessage();
        if (old != null && applyChannel.getLatestMessageId().equals(old)) {
            return;
        }
        try {
            applyChannel.sendMessage(ApplicationFormats.applyMessage(config.getText())).queue(posted -> {
                store.setApplyMessage(posted.getId());
                if (old != null) {
                    applyChannel.deleteMessageById(old).queue(null,
                            failure -> LOG.warn("Can't delete the old Apply message in #{}: {}",
                                    applyChannel.getName(), failure.toString()));
                }
            }, failure -> LOG.warn("Can't move the Apply message in #{}: {}", applyChannel.getName(),
                    failure.toString()));
        } catch (RuntimeException e) {
            // JDA refuses at once when the bot has lost a permission in the channel
            LOG.warn("Can't move the Apply message in #{}: {}", applyChannel.getName(), e.toString());
        }
    }

    /**
     * Sends the promote command for every approved applicant this game server has not promoted yet. Called on the
     * hub thread when the server reports that it has started; returns at once.
     *
     * @param server the game server's id.
     */
    public void serverStarted(String server) {
        for (Application waiting : store.waiting(server)) {
            promote(waiting);
        }
    }

    /**
     * Called on one of JDA's threads when someone clicks a button under any message of the bot's. The Apply button
     * opens the form; Approve decides at once; Reject opens the form that asks for the reason.
     */
    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        String id = event.getComponentId();
        if (id.equals(ApplicationFormats.APPLY_BUTTON)) {
            // The form is the one answer a click gets, so nothing may answer before it
            event.replyModal(ApplicationFormats.applyForm(config.getServers())).queue();
            return;
        }
        int number = ApplicationFormats.number(id, ApplicationFormats.APPROVE_BUTTON);
        if (number > 0) {
            approve(event, number);
            return;
        }
        number = ApplicationFormats.number(id, ApplicationFormats.REJECT_BUTTON);
        if (number > 0) {
            askReason(event, number);
        }
    }

    /** Called on one of JDA's threads when someone sends in a form of the bot's: an application, or a reason. */
    @Override
    public void onModalInteraction(ModalInteractionEvent event) {
        String id = event.getModalId();
        if (id.equals(ApplicationFormats.APPLY_FORM)) {
            applied(event);
            return;
        }
        int number = ApplicationFormats.number(id, ApplicationFormats.REJECT_FORM);
        if (number > 0) {
            reject(event, number);
        }
    }

    /**
     * Takes an application form. Every answer goes only to the applicant. The checks come first, then the
     * screenshot is fetched, and only then is the application recorded, so that as little as possible can fail
     * once it has a number.
     */
    private void applied(ModalInteractionEvent event) {
        // Fetching the screenshot takes longer than the three seconds Discord waits for an answer
        event.deferReply(true).queue();
        InteractionHook hook = event.getHook();
        ApplicationsConfig current = config;
        String typed = text(event, ApplicationFormats.NAME_FIELD);
        String name = typed == null ? null : typed.trim();
        ModalMapping picked = event.getValue(ApplicationFormats.SERVER_FIELD);
        List<String> chosen = picked == null ? Collections.<String>emptyList() : picked.getAsStringList();
        ModalMapping uploaded = event.getValue(ApplicationFormats.SCREENSHOT_FIELD);
        List<Message.Attachment> files = uploaded == null ? Collections.<Message.Attachment>emptyList()
                : uploaded.getAsAttachmentList();
        Message.Attachment file = files.size() == 1 ? files.get(0) : null;
        String refusal = ApplicationChecks.refusal(current, name, chosen, files.size(),
                file != null && file.isImage(), file == null ? 0 : file.getSize(),
                staffChannel.getGuild().getMaxFileSize());
        if (refusal != null) {
            hook.editOriginal(refusal).queue();
            return;
        }
        ApplicationServer server = current.server(chosen.get(0));
        String user = event.getUser().getId();
        // A form's own file link stops working, so the staff post gets the file itself
        file.getProxy().download().whenComplete((stream, error) -> {
            if (error != null) {
                LOG.warn("Can't fetch the screenshot of Discord user {}: {}", user, error.toString());
                hook.editOriginal(ApplicationFormats.notFetched()).queue();
                return;
            }
            try {
                post(hook, user, name, server, stream, file.getFileName());
            } catch (RuntimeException e) {
                LOG.error("Can't take the application of Discord user {}", user, e);
                hook.editOriginal(ApplicationFormats.notPosted()).queue();
            }
        });
    }

    /**
     * Records an application and posts it in the staff channel with its screenshot and the two buttons, then tells
     * the applicant. Called on one of JDA's threads once the screenshot is fetched.
     *
     * @param hook where the applicant's hidden answer goes.
     * @param user the applicant's Discord user id.
     * @param name the Minecraft name, already checked.
     * @param server the game server, from the config in use.
     * @param screenshot the fetched file.
     * @param fileName the name the applicant's file had.
     */
    private void post(InteractionHook hook, String user, String name, ApplicationServer server,
            InputStream screenshot, String fileName) {
        Application application = store.add(user, name, server.getId(), now());
        if (application == null) {
            close(screenshot);
            hook.editOriginal(ApplicationFormats.alreadyPending(server.getName())).queue();
            return;
        }
        int number = application.getNumber();
        try {
            // It names the applicant with <@id>, which pings nobody inside an embed
            staffChannel.sendMessageEmbeds(ApplicationFormats.staffEmbed(application, server.getName()))
                    .addFiles(FileUpload.fromData(screenshot, fileName))
                    .setComponents(ApplicationFormats.staffButtons(number))
                    .queue(posted -> {
                        store.setStaffMessage(number, posted.getId());
                        hook.editOriginal(ApplicationFormats.sent(server.getName(), resultsChannel.getId())).queue();
                    }, failure -> notPosted(hook, number, failure));
        } catch (RuntimeException e) {
            // JDA refuses at once when the bot has lost a permission in the channel
            close(screenshot);
            notPosted(hook, number, e);
        }
    }

    /**
     * Closes an application that has a number but never reached the staff channel, so the applicant can apply
     * again, and tells them. Nothing is posted in the results channel: staff never saw it.
     */
    private void notPosted(InteractionHook hook, int number, Throwable failure) {
        LOG.warn("Can't post application {} in #{}: {}", number, staffChannel.getName(), failure.toString());
        store.reject(number, self, now(), ApplicationFormats.NOT_POSTED);
        hook.editOriginal(ApplicationFormats.notPosted()).queue();
    }

    /**
     * Approves an application for the staff member who clicked Approve: the staff post says so and loses its
     * buttons, the applicant gets the server's role and is told, and the promote command goes to the game server.
     */
    private void approve(ButtonInteractionEvent event, int number) {
        if (!staff.test(event.getMember())) {
            event.reply(ApplicationFormats.notStaff()).setEphemeral(true).queue();
            return;
        }
        Application pending = store.get(number);
        if (pending == null || pending.getStatus() != ApplicationStatus.PENDING) {
            event.reply(ApplicationFormats.alreadyDecided(number)).setEphemeral(true).queue();
            return;
        }
        // The config may have changed since they applied, and the role comes from it
        ApplicationServer server = config.server(pending.getServer());
        if (server == null) {
            event.reply(ApplicationFormats.serverGone(pending.getServer())).setEphemeral(true).queue();
            return;
        }
        // Two clicks at the same moment both get this far; the store lets only the first through
        Application approved = store.approve(number, event.getUser().getId(), now());
        if (approved == null) {
            event.reply(ApplicationFormats.alreadyDecided(number)).setEphemeral(true).queue();
            return;
        }
        LOG.info("{} approved application {}: {} for {}", event.getUser().getName(), number, approved.getName(),
                approved.getServer());
        // The promote command goes out only once this edit is through, whether it worked or not: the game
        // server's answer edits the same post, and two edits under way at once could land in either order
        event.editMessageEmbeds(ApplicationFormats.staffEmbed(approved, server.getName()))
                .setContent(NO_CONTENT)
                .setComponents(Collections.emptyList())
                .queue(done -> promote(approved), failure -> {
                    LOG.warn("Can't edit the staff post of application {}: {}", number, failure.toString());
                    promote(approved);
                });
        giveRole(approved, server);
        tell(approved, server.getName());
    }

    /** Opens the form that asks the staff member who clicked Reject for the reason. */
    private void askReason(ButtonInteractionEvent event, int number) {
        if (!staff.test(event.getMember())) {
            event.reply(ApplicationFormats.notStaff()).setEphemeral(true).queue();
            return;
        }
        Application pending = store.get(number);
        if (pending == null || pending.getStatus() != ApplicationStatus.PENDING) {
            event.reply(ApplicationFormats.alreadyDecided(number)).setEphemeral(true).queue();
            return;
        }
        event.replyModal(ApplicationFormats.rejectForm(number)).queue();
    }

    /**
     * Rejects an application for the staff member who sent in the reason: the staff post says so and loses its
     * buttons, and the applicant is told with the reason.
     */
    private void reject(ModalInteractionEvent event, int number) {
        // Checked again: a form can be sent in long after the click that opened it
        if (!staff.test(event.getMember())) {
            event.reply(ApplicationFormats.notStaff()).setEphemeral(true).queue();
            return;
        }
        String typed = text(event, ApplicationFormats.REASON_FIELD);
        String reason = typed == null ? "" : typed.trim();
        if (!Protocol.REASON.matcher(reason).matches()) {
            event.reply(ModerationFormats.notAReason()).setEphemeral(true).queue();
            return;
        }
        Application rejected = store.reject(number, event.getUser().getId(), now(), reason);
        if (rejected == null) {
            event.reply(ApplicationFormats.alreadyDecided(number)).setEphemeral(true).queue();
            return;
        }
        LOG.info("{} rejected application {}: {} for {}", event.getUser().getName(), number, rejected.getName(),
                rejected.getServer());
        String serverName = serverName(rejected.getServer());
        // The form came from the button under the staff post, so this edits that post
        event.editMessageEmbeds(ApplicationFormats.staffEmbed(rejected, serverName))
                .setContent(NO_CONTENT)
                .setComponents(Collections.emptyList()).queue();
        tell(rejected, serverName);
    }

    /**
     * Gives an approved applicant the Discord role of their game server. A failure is noted under the staff post
     * for staff to put right by hand: the applicant has left the Discord server, the role is gone, or the bot's
     * own role is not above it.
     */
    private void giveRole(Application approved, ApplicationServer server) {
        Guild guild = staffChannel.getGuild();
        Role role = guild.getRoleById(server.getRoleId());
        if (role == null) {
            note(approved, ApplicationFormats.roleFailed(approved.getNumber(),
                    "The role " + server.getRoleId() + " does not exist."));
            return;
        }
        try {
            guild.addRoleToMember(UserSnowflake.fromId(approved.getUser()), role).queue(null, failure -> note(
                    approved, ApplicationFormats.roleFailed(approved.getNumber(), String.valueOf(failure.getMessage()))));
        } catch (RuntimeException e) {
            // JDA refuses at once when the bot's own role is not above the one to give
            note(approved, ApplicationFormats.roleFailed(approved.getNumber(), String.valueOf(e.getMessage())));
        }
    }

    /**
     * Tells the applicant the result in the results channel. This is the one message of the bot's that pings, and
     * it pings the applicant only.
     */
    private void tell(Application decided, String serverName) {
        try {
            resultsChannel.sendMessage(ApplicationFormats.result(decided, serverName))
                    .mentionUsers(Collections.singletonList(decided.getUser()))
                    .queue(null, failure -> LOG.warn("Can't tell the applicant of application {} the result: {}",
                            decided.getNumber(), failure.toString()));
        } catch (RuntimeException e) {
            LOG.warn("Can't tell the applicant of application {} the result: {}", decided.getNumber(), e.toString());
        }
    }

    /**
     * Sends the promote command for an approved applicant to their game server. A server that answers has run it:
     * the staff post then says whether the game called it a success, and the game's own output goes under the
     * post either way, since a game's "success" is not reliable. A server that gives no answer, because it is
     * offline or too slow, leaves the application waiting for that server's next start. Safe from any thread;
     * returns at once.
     */
    private void promote(Application approved) {
        int number = approved.getNumber();
        if (!promoting.add(number)) {
            return;
        }
        context.runCommand(approved.getServer(), PROMOTE, config.getPromoteCommand(),
                Collections.singletonList(approved.getName())).whenComplete((answer, error) -> {
                    // On the hub thread
                    promoting.remove(number);
                    if (error != null) {
                        LOG.info("Application {}: {} is not promoted on {} yet: {}", number, approved.getName(),
                                approved.getServer(), error.getMessage());
                        return;
                    }
                    try {
                        Application promoted = store.setPromotion(number,
                                answer.isOk() ? PromotionState.DONE : PromotionState.FAILED);
                        if (promoted == null) {
                            return;
                        }
                        refresh(promoted);
                        for (String message : DiscordFormats.commandMessages(promoted.getServer(), PROMOTE,
                                answer.isOk(), answer.getOutput(), answer.isTruncated())) {
                            note(promoted, message);
                        }
                    } catch (RuntimeException e) {
                        // Without this an error here would vanish inside the future
                        LOG.error("Can't record the promotion of application {}", number, e);
                    }
                });
    }

    /** Edits an application's staff post into what the application says now. Returns at once. */
    private void refresh(Application application) {
        if (application.getStaffMessage() == null) {
            return;
        }
        try {
            staffChannel.editMessageEmbedsById(application.getStaffMessage(),
                    ApplicationFormats.staffEmbed(application, serverName(application.getServer())))
                    .setContent(NO_CONTENT)
                    .queue(null, failure -> LOG.warn("Can't edit the staff post of application {}: {}",
                            application.getNumber(), failure.toString()));
        } catch (RuntimeException e) {
            LOG.warn("Can't edit the staff post of application {}: {}", application.getNumber(), e.toString());
        }
    }

    /** Posts a line in the staff channel as an answer to an application's staff post. It pings nobody. */
    private void note(Application application, String text) {
        try {
            staffChannel.sendMessage(text).setMessageReference(application.getStaffMessage())
                    .mentionRepliedUser(false)
                    .queue(null, failure -> LOG.warn("Can't post in #{} about application {}: {}",
                            staffChannel.getName(), application.getNumber(), failure.toString()));
        } catch (RuntimeException e) {
            LOG.warn("Can't post in #{} about application {}: {}", staffChannel.getName(),
                    application.getNumber(), e.toString());
        }
    }

    /** The name the config in use gives a game server, or its id when the config no longer lists it. */
    private String serverName(String id) {
        ApplicationServer server = config.server(id);
        return server == null ? id : server.getName();
    }

    /** @return what was typed into a form's text field, or null when the form came back without that field. */
    private static String text(ModalInteractionEvent event, String field) {
        ModalMapping value = event.getValue(field);
        return value == null ? null : value.getAsString();
    }

    /** Now, in seconds since the start of 1970, which is how Discord counts time. */
    private static long now() {
        return System.currentTimeMillis() / 1000;
    }

    /** Closes a fetched file that is not posted after all. */
    private static void close(InputStream stream) {
        try {
            stream.close();
        } catch (IOException e) {
            LOG.debug("Can't close a fetched screenshot: {}", e.toString());
        }
    }

    /**
     * @param key the config key that named the channel, for the message.
     * @param id the channel's id.
     * @return that channel.
     * @throws IllegalArgumentException if it is not a text channel the bot can see, or the bot may not send
     *         messages there.
     */
    private static TextChannel channel(JDA jda, String key, String id) {
        TextChannel found = jda.getTextChannelById(id);
        if (found == null) {
            throw new IllegalArgumentException(
                    "applications." + key + " " + id + " is not a text channel the bot can see");
        }
        if (!found.canTalk()) {
            throw new IllegalArgumentException("the bot may not send messages in #" + found.getName());
        }
        return found;
    }

    /**
     * Edits the message with the Apply button into a new one without waiting for Discord, for a /reload. When
     * someone deleted the message, or the store remembers none, it is posted and the store remembers the new one.
     */
    private void updateApplyMessage(MessageCreateData message) {
        String id = store.getApplyMessage();
        try {
            if (id == null) {
                postApplyMessage(message);
                return;
            }
            applyChannel.editMessageById(id, MessageEditData.fromCreateData(message)).queue(null, failure -> {
                if (failure instanceof ErrorResponseException
                        && ((ErrorResponseException) failure).getErrorResponse() == ErrorResponse.UNKNOWN_MESSAGE) {
                    postApplyMessage(message);
                } else {
                    LOG.warn("Can't edit the Apply message in #{}: {}", applyChannel.getName(), failure.toString());
                }
            });
        } catch (RuntimeException e) {
            // JDA refuses at once when the bot has lost a permission in the channel
            LOG.warn("Can't show the Apply message in #{}: {}", applyChannel.getName(), e.toString());
        }
    }

    /** Posts the message with the Apply button without waiting for Discord, and has the store remember it. */
    private void postApplyMessage(MessageCreateData message) {
        applyChannel.sendMessage(message).queue(posted -> store.setApplyMessage(posted.getId()),
                failure -> LOG.warn("Can't post the Apply message in #{}: {}", applyChannel.getName(),
                        failure.toString()));
    }

    /**
     * Shows a message as the one with the Apply button. The message the store remembers is edited into it, so the
     * button stays where people know it. When the store remembers none, or someone deleted it, the message is
     * posted and the store remembers the new one. It waits for Discord's answer, so it is only for startup.
     *
     * @throws RuntimeException if Discord refuses the edit or the post, for example because the bot has lost a
     *         permission in the channel.
     */
    private void showApplyMessage(MessageCreateData message) {
        String id = store.getApplyMessage();
        if (id != null) {
            try {
                applyChannel.editMessageById(id, MessageEditData.fromCreateData(message)).complete();
                return;
            } catch (ErrorResponseException e) {
                // Someone deleted it, so a new one is posted below. Any other refusal is a real problem
                if (e.getErrorResponse() != ErrorResponse.UNKNOWN_MESSAGE) {
                    throw e;
                }
            }
        }
        String posted = applyChannel.sendMessage(message).complete().getId();
        store.setApplyMessage(posted);
    }
}
