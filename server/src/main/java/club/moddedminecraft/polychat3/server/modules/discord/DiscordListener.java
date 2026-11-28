package club.moddedminecraft.polychat3.server.modules.discord;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.Protocol;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.server.module.ModuleContext;

import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

/**
 * Hears what happens in Discord: sends what people type in the chat channel to the game servers, and answers the
 * bot's slash commands.
 */
final class DiscordListener extends ListenerAdapter {
    private static final Logger LOG = LoggerFactory.getLogger(DiscordListener.class);
    private final ModuleContext context;
    /** The module this listener belongs to, which holds the config in use. */
    private final DiscordModule module;
    /** The server id Discord's chat carries. */
    private final String serverId;
    /** The id of the chat channel. Messages anywhere else are ignored. */
    private final String chatChannelId;

    DiscordListener(ModuleContext context, DiscordModule module, String serverId, String chatChannelId) {
        this.context = context;
        this.module = module;
        this.serverId = serverId;
        this.chatChannelId = chatChannelId;
    }

    /**
     * Called by JDA, on one of its own threads, for every message the bot can see. A bot's or a webhook's message
     * is ignored, which also keeps the bot's own posts from going back to the game.
     */
    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (!event.getChannel().getId().equals(chatChannelId)) {
            return;
        }
        if (event.getAuthor().isBot() || event.isWebhookMessage()) {
            return;
        }
        String text = Sanitiser.clean(event.getMessage().getContentStripped(),
                event.getMessage().getAttachments().size());
        if (text.isEmpty()) {
            return;
        }
        // A nickname is typed by its owner, so it is cleaned like the text; an account name is plain already
        String name = Sanitiser.clean(event.getMember().getEffectiveName(), 0);
        if (name.isEmpty()) {
            name = event.getAuthor().getName();
        }
        context.chat(serverId, name, event.getAuthor().getId(), text);
    }

    /**
     * Called by JDA, on one of its own threads, when someone runs one of the bot's slash commands. Each answer is
     * first "thinking", since Discord wants a reaction within 3 seconds, then the real one once the hub has it.
     * /online lists every game server and who is on it; /tps and /restart run a fixed command on one game server,
     * and /exec runs the command the person typed, on one game server or, with "all" as the server, on every one
     * that is running. /reload reads the bot's config file again and answers at once, only to the person who ran
     * it. /mute and /unmute stop and allow a player's chat on every game server, and also answer only the person
     * who ran them. /restart, /exec, /reload, /mute and /unmute are refused unless the person holds an admin role.
     */
    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (event.getName().equals("online")) {
            event.deferReply().queue();
            context.serverList().thenAccept(servers -> {
                event.getHook().editOriginal(DiscordFormats.online(servers)).queue();
            }).exceptionally(error -> failed(event, error));
        }
        if (event.getName().equals("tps")) {
            String server = event.getOption("server").getAsString().toLowerCase(Locale.ROOT);
            run(event, server, "tps", "forge tps", Collections.emptyList());
        }
        if (event.getName().equals("restart")) {
            if (!isAdmin(event)) {
                event.reply("You may not use /restart.").setEphemeral(true).queue();
                return;
            }
            String server = event.getOption("server").getAsString().toLowerCase(Locale.ROOT);
            run(event, server, "restart", "stop", Collections.emptyList());
        }
        if (event.getName().equals("exec")) {
            if (!isAdmin(event)) {
                event.reply("You may not use /exec.").setEphemeral(true).queue();
                return;
            }
            String server = event.getOption("server").getAsString().toLowerCase(Locale.ROOT);
            String command = event.getOption("command").getAsString();
            if (server.equals("all")) {
                runOnAll(event, command);
                return;
            }
            run(event, server, "exec", "$args", Collections.singletonList(command));
        }
        if (event.getName().equals("reload")) {
            if (!isAdmin(event)) {
                event.reply("You may not use /reload.").setEphemeral(true).queue();
                return;
            }
            String reply;
            try {
                reply = DiscordFormats.reloaded(module.reload());
                LOG.info("{} reloaded the Discord config", event.getUser().getName());
            } catch (IOException | IllegalArgumentException e) {
                reply = DiscordFormats.reloadFailed(e.getMessage());
                LOG.warn("{} asked to reload the Discord config; it was refused: {}", event.getUser().getName(),
                        e.getMessage());
            }
            // Sent in one place, so the answer is hidden from everyone else whichever way the reload went
            event.reply(reply).setEphemeral(true).queue();
        }
        if (event.getName().equals("mute")) {
            if (!isAdmin(event)) {
                event.reply("You may not use /mute.").setEphemeral(true).queue();
                return;
            }
            mute(event, true);
        }
        if (event.getName().equals("unmute")) {
            if (!isAdmin(event)) {
                event.reply("You may not use /unmute.").setEphemeral(true).queue();
                return;
            }
            mute(event, false);
        }
    }

    /**
     * @return true if the person who ran the command holds one of the admin roles. False when it can't be told who
     *         they are in this Discord server.
     */
    private boolean isAdmin(SlashCommandInteractionEvent event) {
        if (event.getMember() == null) {
            return false;
        }
        List<String> roles = new ArrayList<>();
        for (Role role : event.getMember().getRoles()) {
            roles.add(role.getId());
        }
        return Admins.isAdmin(module.adminRoleIds(), roles);
    }

    /**
     * Mutes or unmutes the player a /mute or /unmute names, and answers only the person who ran it. The player is
     * someone online on any game server with that name; when nobody is, the text goes to the hub as it is, which
     * takes it if it is a UUID. A name that players with different UUIDs share is refused.
     *
     * @param muted true for /mute, false for /unmute.
     */
    private void mute(SlashCommandInteractionEvent event, boolean muted) {
        String typed = event.getOption("player").getAsString().trim();
        String by = event.getUser().getId();
        event.deferReply(true).queue();
        context.serverList().thenAccept(servers -> {
            List<String> uuids = Players.uuidsNamed(servers, typed);
            if (uuids.size() > 1) {
                answerHidden(event, DiscordFormats.muteAmbiguous(typed, uuids));
                return;
            }
            String target = uuids.isEmpty() ? typed : uuids.get(0);
            // The name as the game spells it, also when a UUID was typed; what was typed when they aren't online
            String online = Players.nameOf(servers, target);
            String name = online != null ? online : typed;
            context.mute(target, muted, by).whenComplete((changed, error) -> {
                // An error here means the hub refused target: it is not a UUID
                String reply = error != null ? DiscordFormats.muteFailed(typed)
                        : DiscordFormats.muteDone(name, target, muted, changed);
                answerHidden(event, reply);
            });
        }).exceptionally(error -> failed(event, error));
    }

    /**
     * Puts text in place of "thinking". Only the person who ran the command sees it when the "thinking" was hidden,
     * as deferReply(true) makes it.
     */
    private static void answerHidden(SlashCommandInteractionEvent event, String text) {
        event.getHook().editOriginal(text).setAllowedMentions(Collections.emptySet()).queue();
    }

    /**
     * What a command's chain ends with, as {@code .exceptionally(error -> failed(event, error))}. Without it a
     * mistake inside the chain would be lost, with no log line and "thinking" left for good. Logs the mistake and
     * says in place of "thinking" that something went wrong.
     *
     * @return null, always: exceptionally wants a value to carry on with, and these chains carry none.
     */
    private static Void failed(SlashCommandInteractionEvent event, Throwable error) {
        LOG.error("Couldn't answer /{} from {}", event.getName(), event.getUser().getName(), error);
        answerHidden(event, "Something went wrong, see the hub log.");
        return null;
    }

    /**
     * Answers a slash command with "thinking", then with the result of a command run on one game server. Text that
     * can't be a server id is refused first, in a reply only the person who ran the command sees, and is never
     * repeated back: Discord lets a person type thousands of characters there, more than one message holds.
     */
    private void run(SlashCommandInteractionEvent event, String server, String name, String defaultCommand,
            List<String> args) {
        // Before deferReply: a command can be answered only once, and "thinking" is already an answer
        if (!Protocol.SERVER_ID.matcher(server).matches()) {
            event.reply(DiscordFormats.notAServer()).setEphemeral(true).queue();
            return;
        }
        event.deferReply().queue();
        answer(event, server, name, defaultCommand, args);
    }

    /**
     * Runs a command on every game server that is running, for /exec all, and posts each server's result as it
     * comes in. Says so when no server is running, so "thinking" never stays.
     */
    private void runOnAll(SlashCommandInteractionEvent event, String command) {
        event.deferReply().queue();
        context.serverList().thenAccept(servers -> {
            int asked = 0;
            for (S2CServerEntry server : servers) {
                if (!DiscordFormats.running(server.getState())) {
                    continue;
                }
                answer(event, server.getId(), "exec", "$args", Collections.singletonList(command));
                asked++;
            }
            if (asked == 0) {
                event.getHook().sendMessage("No game server is running.").queue();
            }
        }).exceptionally(error -> failed(event, error));
    }

    /**
     * Runs a command on one game server and posts its result, or why there is none, in a reply that is already
     * "thinking". The first message posted takes the place of "thinking"; output too long for one message carries
     * on in the next ones.
     */
    private void answer(SlashCommandInteractionEvent event, String server, String name, String defaultCommand,
            List<String> args) {
        context.runCommand(server, name, defaultCommand, args).whenComplete((answer, error) -> {
            List<String> messages;
            if (error != null) {
                messages = Collections.singletonList(DiscordFormats.commandFailed(server, name, error.getMessage()));
            } else {
                messages = DiscordFormats.commandMessages(server, name, answer.isOk(),
                        answer.getOutput(), answer.isTruncated());
            }
            for (String message : messages) {
                event.getHook().sendMessage(message).setAllowedMentions(Collections.emptySet()).queue();
            }
        });
    }
}
