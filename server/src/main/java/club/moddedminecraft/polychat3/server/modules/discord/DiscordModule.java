package club.moddedminecraft.polychat3.server.modules.discord;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CChatMessage;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerJoin;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerLeave;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerStatus;
import club.moddedminecraft.polychat3.server.module.Module;
import club.moddedminecraft.polychat3.server.module.ModuleContext;
import club.moddedminecraft.polychat3.server.modules.discord.applications.ApplicationStore;
import club.moddedminecraft.polychat3.server.modules.discord.applications.Applications;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.requests.GatewayIntent;
import net.dv8tion.jda.api.requests.restaction.CommandListUpdateAction;
import net.dv8tion.jda.api.utils.messages.MessageRequest;

/** Joins the network's chat with one Discord channel, through a bot. */
public class DiscordModule implements Module {
    private static final Logger LOG = LoggerFactory.getLogger(DiscordModule.class);
    /** The server id Discord's chat carries. No game server may use it. */
    private static final String SERVER_ID = "discord";
    /** The server name Discord's chat carries. */
    private static final String SERVER_NAME = "Discord";
    /**
     * How often the info message is checked against the state of the game servers. The check is local; Discord only
     * hears from the bot when the message changed.
     */
    private static final int INFO_REFRESH_SECONDS = 10;
    /** How often the message with the Apply button is moved back to the bottom of its channel, if it isn't there. */
    private static final int APPLY_MOVE_MINUTES = 5;

    private ModuleContext context;
    /** The config in use. A reload puts a new one here on the hub thread while JDA's threads read it too. */
    private volatile DiscordConfig config;
    /**
     * The config the hub started with: the token the bot logged in with and the channels it looked up. Set once in
     * enable, before the bot's threads exist, and never changed.
     */
    private DiscordConfig started;
    /** The bot; null until enable has logged it in. */
    private JDA jda;
    /** The Discord channel where game chat and Discord chat meet; null until enable has found it. */
    private TextChannel chatChannel;
    /** The bot's info message; null when the config names no info channel. */
    private InfoPanel infoPanel;
    /** Applications to join a game server; null when the config has them switched off. */
    private Applications applications;
    /** The timer that keeps the info message up to date; null when there is no info message. */
    private ScheduledFuture<?> infoTimer;
    /** The timer that keeps the Apply message at the bottom of its channel; null when applications are off. */
    private ScheduledFuture<?> applyTimer;
    /** The last state posted for each server, by id, so a repeated status isn't posted twice. Hub thread only. */
    private final Map<String, ServerState> states = new HashMap<>();
    /**
     * When each server that is down went down, by id, in seconds since the start of 1970, which is how Discord
     * counts time. A server that is up has no entry. Hub thread only.
     */
    private final Map<String, Long> downSince = new HashMap<>();

    @Override
    public String id() {
        return "discord";
    }

    @Override
    public void enable(ModuleContext context) throws Exception {
        DiscordConfig config = context.config(DiscordConfig.class);
        config.validate();
        this.context = context;
        this.config = config;
        started = config;
        context.claim(SERVER_ID, SERVER_NAME);
        // No message the bot sends may ping anyone, whatever text it carries
        MessageRequest.setDefaultMentions(Collections.emptySet());
        jda = JDABuilder.createLight(config.getBotToken(), GatewayIntent.GUILD_MESSAGES, GatewayIntent.MESSAGE_CONTENT)
                .build();
        jda.awaitReady();
        LOG.info("Discord bot connected as {}", jda.getSelfUser().getName());
        chatChannel = jda.getTextChannelById(config.getChatChannelId());
        if (chatChannel == null) {
            throw new IllegalArgumentException(
                    "chat_channel_id " + config.getChatChannelId() + " is not a text channel the bot can see");
        }
        if (!chatChannel.canTalk()) {
            throw new IllegalArgumentException("the bot may not send messages in #" + chatChannel.getName());
        }
        LOG.info("Discord chat channel is #{}", chatChannel.getName());
        if (config.hasInfoChannel()) {
            infoPanel = new InfoPanel(jda, config.getInfoChannelId());
            // No game server can have connected yet, so the first message is built from an empty list
            showInfo(Collections.emptyList());
            infoTimer = context.every(INFO_REFRESH_SECONDS, TimeUnit.SECONDS, this::refreshInfo);
        }
        if (config.isApplications()) {
            ApplicationStore store = new ApplicationStore(Paths.get("config/discord-applications.json"));
            store.load();
            applications = new Applications(jda, config.getApplications(), store, context, this::isModerator);
            jda.addEventListener(applications);
            applyTimer = context.every(APPLY_MOVE_MINUTES, TimeUnit.MINUTES, applications::keepApplyMessageLast);
        }
        context.onRelayed(this::relayed);
        jda.addEventListener(
                new DiscordListener(context, this, SERVER_ID, config.getChatChannelId()),
                new WhitelistCommand(context, this::isAdmin));
        CommandListUpdateAction commands = chatChannel.getGuild().updateCommands().addCommands(
                Commands.slash("online", "Show every game server and who is on it"),
                Commands.slash("tps", "Show how well a game server keeps up")
                        .addOption(OptionType.STRING, "server", "The server's id, for example a5", true),
                Commands.slash("restart", "Restart a game server")
                        .addOption(OptionType.STRING, "server", "The server's id, for example a5", true),
                Commands.slash("exec", "Run a console command on a game server")
                        .addOption(OptionType.STRING, "server", "The server's id, for example a5, or all", true)
                        .addOption(OptionType.STRING, "command", "The command you want to run", true),
                Commands.slash("reload", "Read the bot's config file again"),
                WhitelistCommand.command(),
                Commands.slash("mute", "Mute a player on every server")
                        .addOption(OptionType.STRING, "player",
                                "The player's name if they are online, or their UUID", true)
                        .addOption(OptionType.STRING, "duration",
                                "How long, for example 30m, 12h or 7d. Leave it out to mute for good", false),
                Commands.slash("unmute", "Unmute a player on every server")
                        .addOption(OptionType.STRING, "player",
                                "The player's name if they are online, or their UUID", true));
        // Off, these five are not registered, so Discord shows them to nobody
        if (config.isGameModeration()) {
            commands.addCommands(
                    Commands.slash("ban", "Ban a player on every server")
                            .addOption(OptionType.STRING, "player", "The player's Minecraft name", true)
                            .addOption(OptionType.STRING, "reason", "Why, in one line", true)
                            .addOption(OptionType.STRING, "duration",
                                    "How long, for example 12h, 7d or 2w. Leave it out to ban for good", false),
                    Commands.slash("unban", "Unban a player on every server")
                            .addOption(OptionType.STRING, "player", "The player's Minecraft name", true),
                    Commands.slash("bans", "Show who is banned"),
                    Commands.slash("warn", "Warn a player, who is told in game")
                            .addOption(OptionType.STRING, "player", "The player's Minecraft name", true)
                            .addOption(OptionType.STRING, "reason", "Why, in one line", true),
                    Commands.slash("warnings", "Show the warns a player was given")
                            .addOption(OptionType.STRING, "player", "The player's Minecraft name", true));
        }
        commands.queue();
    }

    @Override
    public void disable() {
        if (infoTimer != null) {
            infoTimer.cancel(false);
        }
        if (applyTimer != null) {
            applyTimer.cancel(false);
        }
        if (jda != null) {
            jda.shutdown();
        }
    }

    /**
     * Reads config/discord.jsonc again and, when it is valid, uses it from now on; the info message follows at its
     * next refresh. When the file can't be read or a setting is invalid, the config in use stays. Called on the
     * hub thread, while JDA's threads read the config.
     *
     * @return the names of the settings that differ from the ones the hub started with and are only read at a
     *         start, so they wait for a restart of the hub; empty when everything in the file is in use.
     * @throws IOException if the file can't be read or isn't valid JSON.
     * @throws IllegalArgumentException naming the first setting that is missing or invalid.
     */
    @Override
    public List<String> reload() throws IOException {
        DiscordConfig loaded = context.config(DiscordConfig.class);
        loaded.validate();
        config = loaded;
        // Switching applications on or off waits for a restart, so only a running one gets the new settings
        if (applications != null && loaded.isApplications()) {
            applications.reload(loaded.getApplications());
        }
        return started.needRestart(loaded);
    }

    /**
     * The ids of the roles whose members may run the commands that change a game server, from the config in use,
     * so a /reload changes who may. Safe from any thread.
     */
    List<String> adminRoleIds() {
        return config.getAdminRoleIds();
    }

    /**
     * The ids of the roles whose members may moderate players, from the config in use, so a /reload changes who
     * may. Safe from any thread.
     */
    List<String> moderatorRoleIds() {
        return config.getModeratorRoleIds();
    }

    /**
     * @param member someone in the Discord server, or null when it can't be told who they are there.
     * @return true if they are an admin, by the config in use. Safe from any thread.
     */
    private boolean isAdmin(Member member) {
        return Admins.isAdmin(adminRoleIds(), DiscordListener.roleIds(member));
    }

    /**
     * @param member someone in the Discord server, or null when it can't be told who they are there.
     * @return true if they may moderate players, by the config in use. Safe from any thread.
     */
    private boolean isModerator(Member member) {
        return Admins.isModerator(adminRoleIds(), moderatorRoleIds(), DiscordListener.roleIds(member));
    }

    /**
     * Gets every relayed frame, on the hub thread, and posts chat, joins, leaves and changes of a server's state in
     * the Discord channel. Skips what came from Discord itself, which is already in the channel.
     */
    private void relayed(S2CRelayed frame) {
        if (!(frame.getServer().equals(SERVER_ID))) {
            if (frame instanceof S2CChatMessage) {
                S2CChatMessage chat = (S2CChatMessage) frame;
                String line = DiscordFormats.chat(chat.getServer(), chat.getPlayer(), chat.getMessage());
                post(line);
            }
            if (frame instanceof S2CPlayerJoin) {
                S2CPlayerJoin join = (S2CPlayerJoin) frame;
                String line = DiscordFormats.joined(join.getServer(), join.getPlayer());
                post(line);
            }
            if (frame instanceof S2CPlayerLeave) {
                S2CPlayerLeave leave = (S2CPlayerLeave) frame;
                String line = DiscordFormats.left(leave.getServer(), leave.getPlayer());
                post(line);
            }
            if (frame instanceof S2CServerStatus) {
                S2CServerStatus status = (S2CServerStatus) frame;
                ServerState previous = states.put(status.getServer(), status.getState());
                if (previous != status.getState()) {
                    String line = DiscordFormats.status(status.getServer(), status.getServerName(), status.getState());
                    post(line);
                }
                // Approved applicants who could not be promoted while this server was down
                if (applications != null && status.getState() == ServerState.STARTED) {
                    applications.serverStarted(status.getServer());
                }
                if (DiscordFormats.running(status.getState())) {
                    downSince.remove(status.getServer());
                } else {
                    downSince.putIfAbsent(status.getServer(), System.currentTimeMillis() / 1000);
                }
            }
        }
    }

    /**
     * Asks the hub what it knows about the game servers and, when the answer comes, shows the info message for it.
     * Run by the info timer, on the hub thread.
     */
    private void refreshInfo() {
        context.serverList().thenAccept(this::showInfo).exceptionally(error -> {
            // Without this an error while building or sending the message would vanish inside the future
            LOG.error("Can't refresh the info message", error);
            return null;
        });
    }

    /** Shows the info message for these servers; nothing is sent when it is the same as the one showing. */
    private void showInfo(List<S2CServerEntry> live) {
        DiscordConfig current = config;
        infoPanel.show(InfoFormats.message(current.getInfoText(), current.getInfoServers(), live, downSince,
                current.getInfoLinks()));
    }

    /**
     * Posts one line in the chat channel, cut to what one Discord message holds: nothing caps the chat or the names
     * a game server sends, and Discord refuses a longer message whole. Returns at once: JDA sends it on its own
     * threads. It pings nobody.
     */
    private void post(String line) {
        chatChannel.sendMessage(DiscordFormats.fit(line, DiscordFormats.MESSAGE_LIMIT))
                .setAllowedMentions(Collections.emptySet()).queue();
    }
}