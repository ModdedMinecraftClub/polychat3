package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.message.MessageBulkDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageDeleteEvent;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import net.dv8tion.jda.api.utils.messages.MessageEditData;

/** The bot's info message: one message in the info channel that the bot keeps up to date. */
final class InfoPanel {
    private static final Logger LOG = LoggerFactory.getLogger(InfoPanel.class);

    /** How many of the channel's newest messages are searched for the bot's own. */
    private static final int HISTORY = 50;

    /** The Discord channel that holds the info message. */
    private final TextChannel channel;
    /**
     * The id of the bot's info message; null until one is found or posted. Volatile: a repost after a deletion sets
     * it from one of JDA's threads.
     */
    private volatile String messageId;
    /**
     * The last message shown, as text, so the same one isn't sent twice; null before the first and after a failed
     * edit. Volatile: a failed edit clears it from one of JDA's threads.
     */
    private volatile String shown;
    /** The last message handed to show, kept so it can be posted again if someone deletes the info message. */
    private volatile MessageCreateData last;
    /** True while a deleted info message is being posted again, so it isn't posted twice. */
    private final AtomicBoolean reposting = new AtomicBoolean();

    /**
     * Finds the info channel and checks that the bot may do there what the info message needs: send a message, show
     * an embed, and read the channel's history to find its own message again after a restart.
     *
     * @param jda the bot, already logged in.
     * @param channelId the info channel's id, from the config.
     * @throws IllegalArgumentException if the bot can't see the channel or lacks one of those permissions, naming
     *         what is missing.
     */
    InfoPanel(JDA jda, String channelId) {
        TextChannel found = jda.getTextChannelById(channelId);
        if (found == null) {
            throw new IllegalArgumentException(
                    "info_channel_id " + channelId + " is not a text channel the bot can see");
        }
        if (!found.canTalk()) {
            throw new IllegalArgumentException("the bot may not send messages in #" + found.getName());
        }
        if (!found.getGuild().getSelfMember().hasPermission(found, Permission.MESSAGE_EMBED_LINKS,
                Permission.MESSAGE_HISTORY)) {
            throw new IllegalArgumentException(
                    "the bot needs Embed Links and Read Message History in #" + found.getName());
        }
        channel = found;
        LOG.info("Discord info channel is #{}", channel.getName());
        messageId = findOwnMessage(jda);
        if (messageId == null) {
            LOG.info("The bot has no info message in #{} yet", channel.getName());
        } else {
            LOG.info("Found the bot's info message {} in #{}", messageId, channel.getName());
        }
        jda.addEventListener(new Deletions());
    }

    /**
     * Shows a message as the info message: posts it if the bot has no info message yet, else edits the one it has
     * into it. A message the same as the last one shown is skipped. Posting waits for Discord's answer, so the
     * first call belongs in startup; an edit returns at once, and a failed one is dealt with in
     * {@link #editFailed}. If someone deletes the info message, the last message shown is posted again.
     *
     * @throws RuntimeException if JDA refuses the post or the edit at once, as it does when the bot has lost a
     *         permission in the channel; the next call tries again.
     */
    void show(MessageCreateData message) {
        // Everything the message holds, as one text, to compare it with the last one
        String now = message.toData().toString();
        if (now.equals(shown)) {
            return;
        }
        shown = now;
        last = message;
        try {
            if (messageId == null) {
                messageId = channel.sendMessage(message).complete().getId();
            } else {
                // The same message in the form an edit takes; it replaces everything the old one showed
                MessageEditData edit = MessageEditData.fromCreateData(message);
                String edited = messageId;
                channel.editMessageById(edited, edit).queue(null, error -> editFailed(edited, error));
            }
        } catch (RuntimeException e) {
            // JDA refuses at once when the bot has lost a permission in the channel. The message wasn't sent, so
            // it must not count as shown, or it would never be sent once the permission is back
            shown = null;
            throw e;
        }
    }

    /**
     * Called on one of JDA's threads when Discord refused an edit of the info message, or couldn't be reached. The
     * message is forgotten as shown, so the next refresh sends it again; if the reason is that someone deleted the
     * info message, it is also posted again.
     *
     * @param edited the id of the message the edit was for.
     */
    private void editFailed(String edited, Throwable error) {
        shown = null;
        if (error instanceof ErrorResponseException
                && ((ErrorResponseException) error).getErrorResponse() == ErrorResponse.UNKNOWN_MESSAGE) {
            repost(edited);
        } else {
            LOG.warn("Can't edit the info message in #{}: {}", channel.getName(), error.toString());
        }
    }

    /**
     * Posts the info message again after someone deleted it, without waiting for Discord. Called on one of JDA's
     * threads, either when Discord says a message was deleted or when an edit found it gone. Both can happen for
     * the same deletion, so only the first call posts.
     *
     * @param deleted the id of the message that is gone.
     */
    private void repost(String deleted) {
        MessageCreateData message = last;
        // Not the info message, or nothing was ever shown, or another call is already posting
        if (!deleted.equals(messageId) || message == null || !reposting.compareAndSet(false, true)) {
            return;
        }
        LOG.warn("The info message in #{} was deleted; posting it again", channel.getName());
        try {
            channel.sendMessage(message).queue(posted -> {
                messageId = posted.getId();
                reposting.set(false);
            }, failure -> notReposted(failure));
        } catch (RuntimeException e) {
            // JDA refuses at once when the bot has lost a permission in the channel
            notReposted(e);
        }
    }

    /**
     * Called when the info message couldn't be posted again. The id stays the deleted one and nothing counts as
     * shown, so the next refresh's edit finds the message gone and tries the post again.
     */
    private void notReposted(Throwable failure) {
        shown = null;
        reposting.set(false);
        LOG.warn("Can't post the info message in #{}: {}", channel.getName(), failure.toString());
    }

    /** Hears, on one of JDA's threads, that messages were deleted, and posts the info message again if it was one. */
    private final class Deletions extends ListenerAdapter {
        @Override
        public void onMessageDelete(MessageDeleteEvent event) {
            repost(event.getMessageId());
        }

        @Override
        public void onMessageBulkDelete(MessageBulkDeleteEvent event) {
            for (String deleted : event.getMessageIds()) {
                repost(deleted);
            }
        }
    }

    /**
     * Looks for the info message the bot posted before, among the newest messages in the channel. It waits for
     * Discord's answer, so it is only for startup.
     *
     * @return the id of the bot's newest message in the channel, or null if none of the newest messages is the
     *         bot's.
     */
    private String findOwnMessage(JDA jda) {
        // Newest first
        List<Message> newest = channel.getHistory().retrievePast(HISTORY).complete();
        for (Message message : newest) {
            if (message.getAuthor().getId().equals(jda.getSelfUser().getId())) {
                return message.getId();
            }
        }
        return null;
    }
}
