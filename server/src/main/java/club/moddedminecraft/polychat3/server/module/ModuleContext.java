package club.moddedminecraft.polychat3.server.module;

import java.io.IOException;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import club.moddedminecraft.polychat3.core.config.ConfigLoader;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRelayed;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CSystemMessage;
import club.moddedminecraft.polychat3.server.hub.Ban;
import club.moddedminecraft.polychat3.server.hub.BanResult;
import club.moddedminecraft.polychat3.server.hub.Hub;
import club.moddedminecraft.polychat3.server.hub.WhitelistEntry;
import club.moddedminecraft.polychat3.server.hub.WhitelistResult;
import club.moddedminecraft.polychat3.server.hub.Warn;

/**
 * What one module may do with the hub. Safe to call from any thread: each call only posts to the hub thread, and
 * timers run there.
 */
public final class ModuleContext {
    private final Hub hub;
    /** The module's id, which names its config file. */
    private final String id;
    /** Every module the hub runs, this one included, in config's order. */
    private final List<Module> modules;

    ModuleContext(Hub hub, String id, List<Module> modules) {
        this.hub = hub;
        this.id = id;
        this.modules = modules;
    }

    /** Sends a systemMessage to every connected game server. */
    public void systemMessage(String message, S2CSystemMessage.Kind kind) {
        hub.systemMessage(message, kind);
    }

    /**
     * Sends a systemMessage to one game server only, such as the countdown before that server's restart. A server
     * that isn't connected misses it.
     *
     * @param server the game server's id, for example a5.
     */
    public void systemMessageTo(String server, String message, S2CSystemMessage.Kind kind) {
        hub.systemMessageTo(server, message, kind);
    }

    /**
     * Runs a command on one game server.
     *
     * @return completed on the hub thread with the server's commandResult, or exceptionally with CommandFailed.
     * @see Hub#runCommand
     */
    public CompletableFuture<C2SCommandResult> runCommand(String server, String name, String defaultCommand,
            List<String> args) {
        return hub.runCommand(server, name, defaultCommand, args);
    }

    /**
     * Adds a handler that gets every relayed frame from now on: chat, joins, leaves, player lists and server
     * status, from game servers and from other modules. It runs on the hub thread, so it must return at once; slow
     * work belongs on the module's own threads.
     */
    public void onRelayed(Consumer<S2CRelayed> handler) {
        hub.onRelayed(handler);
    }

    /**
     * Reserves a server id for this module's chat, so no game server can connect with it. Call it once from
     * enable.
     *
     * @param id the server id the module's frames carry, for example discord.
     * @param name the name they carry as serverName, for example Discord.
     * @throws IllegalArgumentException if id isn't a valid server id.
     */
    public void claim(String id, String name) {
        hub.claim(id, name);
    }

    /**
     * Sends chat from this module to every game server, as a chatMessage from the server id the module claimed.
     *
     * @param server the id this module claimed with claim.
     * @param player the name to show, for example a Discord nickname.
     * @param senderId who sent it, for example a Discord user id.
     */
    public void chat(String server, String player, String senderId, String message) {
        hub.chat(server, player, senderId, message);
    }

    /**
     * What the hub knows about every game server now: its name, state, players and the rest.
     *
     * @return completed on the hub thread with every server in any state, sorted by id.
     */
    public CompletableFuture<List<S2CServerEntry>> serverList() {
        return hub.serverList();
    }

    /**
     * Mutes or unmutes a player on every game server, as a staff member does in game.
     *
     * @param target the player's Minecraft UUID, dashed.
     * @param muted true to mute, false to unmute.
     * @param seconds how long the mute lasts, or null for good and for an unmute.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with true if the mute list changed and false if it already was that way,
     *         or exceptionally with IllegalArgumentException if target isn't a dashed UUID.
     * @see Hub#mute
     */
    public CompletableFuture<Boolean> mute(String target, boolean muted, Long seconds, String by) {
        return hub.mute(target, muted, seconds, by);
    }

    /**
     * Bans a player on every game server, as a staff member does in game with /polychat ban.
     *
     * @param name the player's Minecraft name.
     * @param reason why, in one line.
     * @param seconds how long the ban lasts, or null for good.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with whether the ban list changed and each running game server's answer,
     *         or exceptionally with IllegalArgumentException if name is not a player name or reason is not a reason.
     * @see Hub#ban
     */
    public CompletableFuture<BanResult> ban(String name, String reason, Long seconds, String by) {
        return hub.ban(name, reason, seconds, by);
    }

    /**
     * Unbans a player on every game server, as a staff member does in game with /polychat unban.
     *
     * @param name the player's Minecraft name.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with whether the ban list changed and each running game server's answer,
     *         or exceptionally with IllegalArgumentException if name is not a player name.
     * @see Hub#pardon
     */
    public CompletableFuture<BanResult> pardon(String name, String by) {
        return hub.pardon(name, by);
    }

    /**
     * The ban list, such as for Discord's /bans.
     *
     * @return completed on the hub thread with every entry, banned and pardoned, sorted by name. A copy.
     * @see Hub#bans
     */
    public CompletableFuture<List<Ban>> bans() {
        return hub.bans();
    }

    /**
     * Puts players on the whitelist of every game server.
     *
     * @param names the players' Minecraft names.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with the names that were added and each running game server's answers, or
     *         exceptionally with IllegalArgumentException if one of the names is not a player name; then nobody is
     *         added.
     * @see Hub#whitelist(List, String)
     */
    public CompletableFuture<WhitelistResult> whitelist(List<String> names, String by) {
        return hub.whitelist(names, by);
    }

    /**
     * Takes players off the whitelist of every game server.
     *
     * @param names the players' Minecraft names.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with the names that were removed and each running game server's answers,
     *         or exceptionally with IllegalArgumentException if one of the names is not a player name; then nobody
     *         is removed.
     * @see Hub#unwhitelist
     */
    public CompletableFuture<WhitelistResult> unwhitelist(List<String> names, String by) {
        return hub.unwhitelist(names, by);
    }

    /**
     * The whitelist, such as for Discord's /whitelist list.
     *
     * @return completed on the hub thread with every entry, on the list and removed, sorted by name. A copy.
     * @see Hub#whitelist()
     */
    public CompletableFuture<List<WhitelistEntry>> whitelist() {
        return hub.whitelist();
    }

    /**
     * Warns a player, as a staff member does in game with /polychat warn. The player is shown the warn at once when
     * they are on a running game server, and at their next join otherwise.
     *
     * @param name the player's Minecraft name.
     * @param reason why, in one line.
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with the id of the game server that was asked to show the warn, or with
     *         null when the player is on none; or exceptionally with IllegalArgumentException if name is not a
     *         player name or reason is not a reason.
     * @see Hub#warn
     */
    public CompletableFuture<String> warn(String name, String reason, String by) {
        return hub.warn(name, reason, by);
    }

    /**
     * The warns one player was given, such as for Discord's /warnings.
     *
     * @param name the player's Minecraft name; upper and lower case don't matter.
     * @return completed on the hub thread with every warn that player was given, told or not, the oldest first. A
     *         copy.
     * @see Hub#warnings
     */
    public CompletableFuture<List<Warn>> warnings(String name) {
        return hub.warnings(name);
    }

    /**
     * Runs a task on the hub thread every period, the first time one period from now.
     *
     * @return its handle; cancel(false) stops it, for example in the module's disable().
     */
    public ScheduledFuture<?> every(long period, TimeUnit unit, Runnable runnable) {
        return hub.every(period, unit, runnable);
    }

    /**
     * Asks every module the hub runs, this one included, to read its config file again, such as for Discord's
     * /reload. A module whose file is refused keeps its old settings and the others still reload. The hub's own
     * config, with the list of modules to switch on, is not read again.
     *
     * @return completed on the hub thread with one result for each module, in config's order.
     * @see ModuleLoader#reload
     */
    public CompletableFuture<List<ReloadResult>> reload() {
        return hub.call(() -> ModuleLoader.reload(modules));
    }

    /**
     * The module's config, from config/{id}.jsonc. A missing file is first copied from /defaults/{id}.jsonc in the
     * jar, as for the hub's own config.
     */
    public <T> T config(Class<T> type) throws IOException {
        return ConfigLoader.load(Paths.get("config/" + id + ".jsonc"), type, "/defaults/" + id + ".jsonc");
    }
}
