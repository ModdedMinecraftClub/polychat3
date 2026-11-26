package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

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
    private final ModuleContext context;
    /** The server id Discord's chat carries. */
    private final String serverId;
    /** The id of the chat channel. Messages anywhere else are ignored. */
    private final String chatChannelId;
    /** The ids of the roles whose members may run the commands that change a game server. */
    private final List<String> adminRoleIds;

    DiscordListener(ModuleContext context, String serverId, String chatChannelId, List<String> adminRoleIds) {
        this.context = context;
        this.serverId = serverId;
        this.chatChannelId = chatChannelId;
        this.adminRoleIds = adminRoleIds;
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
     * that is running. /restart and /exec are refused unless the person holds an admin role.
     */
    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (event.getName().equals("online")) {
            event.deferReply().queue();
            context.serverList().thenAccept(servers -> {
                event.getHook().editOriginal(DiscordFormats.online(servers)).queue();
            });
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
        return Admins.isAdmin(adminRoleIds, roles);
    }

    /** Answers a slash command with "thinking", then with the result of a command run on one game server. */
    private void run(SlashCommandInteractionEvent event, String server, String name, String defaultCommand,
            List<String> args) {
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
        });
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
