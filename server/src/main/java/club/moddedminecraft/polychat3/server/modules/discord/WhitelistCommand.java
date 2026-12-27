package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.server.hub.WhitelistResult;
import club.moddedminecraft.polychat3.server.module.ModuleContext;

import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;

/**
 * Discord's /whitelist: /whitelist add and /whitelist remove change the network's whitelist for several players at
 * once, and /whitelist list shows it. For admins only.
 */
final class WhitelistCommand extends ListenerAdapter {
    private static final String NAME = "whitelist";

    private final ModuleContext context;
    /** Answers whether someone in the Discord server is an admin, by the config in use. */
    private final Predicate<Member> admin;

    WhitelistCommand(ModuleContext context, Predicate<Member> admin) {
        this.context = context;
        this.admin = admin;
    }

    /** The command as Discord shows it. */
    static SlashCommandData command() {
        return Commands.slash(NAME, "The whitelist of every game server").addSubcommands(
                new SubcommandData("add", "Put players on the whitelist of every server")
                        .addOption(OptionType.STRING, "players", "Minecraft names, with spaces between them", true),
                new SubcommandData("remove", "Take players off the whitelist of every server")
                        .addOption(OptionType.STRING, "players", "Minecraft names, with spaces between them", true),
                new SubcommandData("list", "Show who is on the whitelist"));
    }

    /** Called by JDA, on one of its own threads, when someone runs any of the bot's slash commands. */
    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        if (!event.getName().equals(NAME)) {
            return;
        }
        if (!admin.test(event.getMember())) {
            event.reply("You may not use /whitelist.").setEphemeral(true).queue();
            return;
        }
        switch (event.getSubcommandName()) {
            case "add":
                change(event, true);
                break;
            case "remove":
                change(event, false);
                break;
            case "list":
                list(event);
                break;
            default:
                // Discord only offers the three above
                break;
        }
    }

    /**
     * Puts the players named on the whitelist, or takes them off it, and answers in the channel: first how many were
     * changed, then, for each game server that refused some of them, which ones and why.
     *
     * @param add true for /whitelist add, false for /whitelist remove.
     */
    private void change(SlashCommandInteractionEvent event, boolean add) {
        List<String> names = WhitelistFormats.names(event.getOption("players").getAsString());
        String refused = WhitelistFormats.refused(names);
        // Before deferReply: a command can be answered only once, and "thinking" is already an answer
        if (refused != null) {
            event.reply(refused).setEphemeral(true).queue();
            return;
        }
        event.deferReply().queue();
        String by = event.getUser().getId();
        CompletableFuture<WhitelistResult> done = add ? context.whitelist(names, by) : context.unwhitelist(names, by);
        done.thenAccept(result -> {
            post(event, Collections.singletonList(WhitelistFormats.done(add, names.size(), result.getChanged(),
                    result.getAnswers().size())));
            for (Map.Entry<String, List<CompletableFuture<C2SCommandResult>>> entry : result.getAnswers().entrySet()) {
                postRefusals(event, entry.getKey(), result.getChanged(), entry.getValue());
            }
        }).exceptionally(error -> DiscordListener.failed(event, error));
    }

    /**
     * Waits until one game server has answered about every player, then posts the ones it refused, if any. Doesn't
     * block: the answers come in on the hub thread.
     *
     * @param server the game server's id.
     * @param names the players it was asked about.
     * @param answers its answers, one for each name in the same order, which may come later.
     */
    private static void postRefusals(SlashCommandInteractionEvent event, String server, List<String> names,
            List<CompletableFuture<C2SCommandResult>> answers) {
        CompletableFuture.allOf(answers.toArray(new CompletableFuture[0])).whenComplete((nothing, error) -> {
            post(event, WhitelistFormats.refusals(server, names, answers));
        });
    }

    /** Answers with the players who are on the whitelist now, in the channel. */
    private void list(SlashCommandInteractionEvent event) {
        event.deferReply().queue();
        context.whitelist().thenAccept(entries -> post(event, WhitelistFormats.list(entries)))
                .exceptionally(error -> DiscordListener.failed(event, error));
    }

    /** Posts messages in a reply that is already "thinking"; the first one takes its place. Pings nobody. */
    private static void post(SlashCommandInteractionEvent event, List<String> messages) {
        for (String message : messages) {
            event.getHook().sendMessage(message).setAllowedMentions(Collections.emptySet()).queue();
        }
    }
}
