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
import club.moddedminecraft.polychat3.server.hub.Hub;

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
     * @param by who did it, for example a Discord user id.
     * @return completed on the hub thread with true if the mute list changed and false if it already was that way,
     *         or exceptionally with IllegalArgumentException if target isn't a dashed UUID.
     * @see Hub#mute
     */
    public CompletableFuture<Boolean> mute(String target, boolean muted, String by) {
        return hub.mute(target, muted, by);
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
