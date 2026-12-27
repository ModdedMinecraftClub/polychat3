package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.server.module.ReloadResult;

import net.dv8tion.jda.api.utils.MarkdownSanitizer;

/**
 * The lines the bot posts in Discord for what happens on the game servers. Names and chat from the game are
 * escaped, so nothing a player types turns into Discord formatting.
 */
public final class DiscordFormats {
    /** The most characters Discord takes in one message. */
    public static final int MESSAGE_LIMIT = 2000;
    /** The most messages one command's output is spread over. */
    static final int MAX_MESSAGES = 5;
    /**
     * The most characters of a reason a reply to /reload shows. Escaping can double a text's length, so this keeps
     * the reply inside {@link #MESSAGE_LIMIT}.
     */
    static final int MAX_REASON = 900;
    /** The most characters of a player name or UUID a mute reply repeats. A UUID is 36 long, a name at most 16. */
    static final int MAX_PLAYER = 40;
    /** The most UUIDs a mute reply lists when players share a name. */
    static final int MAX_UUIDS = 5;

    private DiscordFormats() {
    }

    /** {@code `[A5]` Steve: hi} */
    static String chat(String server, String player, String message) {
        return tag(server) + plain(player) + ": " + plain(message);
    }

    /** {@code `[A5]` Steve joined} */
    static String joined(String server, String player) {
        return tag(server) + plain(player) + " joined";
    }

    /** {@code `[A5]` Steve left} */
    static String left(String server, String player) {
        return tag(server) + plain(player) + " left";
    }

    /** {@code `[A5]` All the Mods 5 started} */
    static String status(String server, String serverName, ServerState state) {
        return tag(server) + plain(serverName) + " " + describe(state);
    }

    /**
     * The answer to /online: one line per server, for example
     * {@code `[A5]` All the Mods 5: started, 2/20 players (Steve, Alex), a5.example.com}. A server that isn't
     * running shows only its state, and the address only shows when the server gave one. Never longer than
     * Discord's {@link #MESSAGE_LIMIT}.
     */
    static String online(List<S2CServerEntry> servers) {
        if (servers.isEmpty()) {
            return "No game server has connected yet.";
        }
        StringBuilder text = new StringBuilder();
        for (S2CServerEntry server : servers) {
            if (text.length() > 0) {
                text.append('\n');
            }
            text.append(tag(server.getId())).append(plain(server.getName())).append(": ")
                    .append(server.getState().name().toLowerCase(Locale.ROOT));
            if (running(server.getState())) {
                text.append(", ").append(server.getPlayers().size()).append('/').append(server.getMaxPlayers())
                        .append(" players");
                if (!server.getPlayers().isEmpty()) {
                    List<String> names = new ArrayList<>();
                    for (PlayerInfo player : server.getPlayers()) {
                        names.add(plain(player.getName()));
                    }
                    text.append(" (").append(String.join(", ", names)).append(')');
                }
            }
            if (server.getAddress() != null && !server.getAddress().isEmpty()) {
                text.append(", ").append(plain(server.getAddress()));
            }
        }
        return fit(text.toString(), MESSAGE_LIMIT);
    }

    /**
     * The reply when a game server answered a command, as the messages to post in order. The first starts with a
     * line such as {@code `[A5]` tps:}, or {@code `[A5]` tps (error):} when the server said it failed, then the
     * output in a code block. Output too long for one message carries on in the next ones, each its own code block
     * and cut between lines where it can be. Past {@link #MAX_MESSAGES} the rest is dropped. The last message says
     * so when output was dropped, here or by the server itself. No message is longer than Discord's
     * {@link #MESSAGE_LIMIT}.
     */
    public static List<String> commandMessages(String server, String name, boolean ok, String output, boolean truncated) {
        String header = tag(server) + plain(name) + (ok ? ":" : " (error):");
        // Three backticks would close the code block early; trailing line breaks would only add empty lines
        String body = output.replace("```", "'''").replaceAll("\\s+$", "");
        if (body.isEmpty()) {
            return Collections.singletonList(header + " no output");
        }
        String open = "```\n";
        String close = "\n```";
        String cutNote = "\nAnswer cut short";
        // Every piece leaves room for the header and the note, though only the first and the last carry them
        int room = MESSAGE_LIMIT - header.length() - 1 - open.length() - close.length() - cutNote.length();
        List<String> pieces = Chunks.split(body, room);
        boolean cut = truncated;
        if (pieces.size() > MAX_MESSAGES) {
            pieces = pieces.subList(0, MAX_MESSAGES);
            cut = true;
        }
        List<String> messages = new ArrayList<>();
        for (int i = 0; i < pieces.size(); i++) {
            // A piece ends with the line break it was cut at, which would show as an empty last line
            String piece = pieces.get(i).replaceAll("\\s+$", "");
            String message = (i == 0 ? header + "\n" : "") + open + piece + close;
            messages.add(i == pieces.size() - 1 && cut ? message + cutNote : message);
        }
        return messages;
    }

    /** The reply when a command got no answer, for example {@code `[A5]` tps failed: a5 is not connected}. */
    static String commandFailed(String server, String name, String reason) {
        return tag(server) + plain(name) + " failed: " + plain(reason);
    }

    /**
     * The reply when what was typed as a server can't be a server id. It doesn't repeat what was typed, which may
     * be far longer than one message holds.
     */
    static String notAServer() {
        return "That is not a server id. Use an id that /online shows, for example a5.";
    }

    /**
     * The reply to /reload: a first line, then one line for each module the hub runs, in config's order. A module
     * that uses its new config is "reloaded", with the settings that wait for a restart of the hub if it has any;
     * one that refused its file says why. The whole reply is cut to what one Discord message holds.
     */
    static String reloadResults(List<ReloadResult> results) {
        StringBuilder text = new StringBuilder(
                "Config files read again. The info message, if there is one, follows at its next refresh.");
        for (ReloadResult result : results) {
            text.append("\n`").append(result.getModule()).append("`: ");
            if (!result.isOk()) {
                text.append("not reloaded, the old settings stay in use: ").append(why(result.getReason()));
            } else if (result.getNeedRestart().isEmpty()) {
                text.append("reloaded");
            } else {
                text.append("reloaded. Changed, but only used after a restart of the hub: `")
                        .append(String.join("`, `", result.getNeedRestart())).append('`');
            }
        }
        return fit(text.toString(), MESSAGE_LIMIT);
    }

    /**
     * Why a config file was refused, as plain text and cut at {@link #MAX_REASON}.
     *
     * @param reason the error's message, or null when it gave none.
     */
    private static String why(String reason) {
        String why = reason == null ? "no reason given" : reason;
        if (why.length() > MAX_REASON) {
            why = why.substring(0, MAX_REASON);
        }
        return plain(why);
    }

    /**
     * The reply to /mute or /unmute once the hub has done it.
     *
     * @param name the player's name, or what the person typed when the player isn't online; a UUID in that case.
     * @param uuid the player's UUID, which the hub accepted.
     * @param muted true for /mute, false for /unmute.
     * @param expires when the mute ends, in seconds since the start of 1970, or null for never and for an unmute.
     * @param changed false if the player already was that way.
     */
    static String muteDone(String name, String uuid, boolean muted, Long expires, boolean changed) {
        String code = "`" + uuid.toLowerCase(Locale.ROOT) + "`";
        // The UUID is always shown: it is the only way to name the player once they are offline
        String who = name.equalsIgnoreCase(uuid) ? code : player(name) + " (" + code + ")";
        if (!changed) {
            return who + (muted ? " was already muted." : " was not muted.");
        }
        if (!muted) {
            return "Unmuted " + who + ".";
        }
        return "Muted " + who + (expires == null ? "" : " until <t:" + expires + ":f>") + ". Once they are offline, /unmute needs that UUID.";
    }

    /** The reply to /mute or /unmute when what was typed is neither the name of someone online nor a UUID. */
    static String muteFailed(String typed) {
        return "No player called " + player(typed)
                + " is online. A player who is offline can only be muted or unmuted by their UUID.";
    }

    /**
     * The reply to /mute or /unmute when players with different UUIDs share the name, so it can't be told which
     * one is meant. At most {@link #MAX_UUIDS} UUIDs are listed.
     */
    static String muteAmbiguous(String typed, List<String> uuids) {
        List<String> shown = new ArrayList<>();
        for (String uuid : uuids.subList(0, Math.min(uuids.size(), MAX_UUIDS))) {
            // Not in a code span: these come from the game servers and no one has checked them yet
            shown.add(player(uuid));
        }
        String list = String.join(", ", shown);
        if (uuids.size() > MAX_UUIDS) {
            list += " and " + (uuids.size() - MAX_UUIDS) + " more";
        }
        return uuids.size() + " players called " + player(typed)
                + " are online. Use the UUID of the one you mean: " + list;
    }

    /** A player name or UUID from outside, cut at {@link #MAX_PLAYER} and shown as typed. */
    private static String player(String text) {
        return plain(text.length() > MAX_PLAYER ? text.substring(0, MAX_PLAYER) : text);
    }

    /**
     * Text made to fit in limit characters. Text that already fits comes back unchanged. Longer text is cut and
     * ends with …, so it is exactly limit characters long.
     */
    public static String fit(String text, int limit) {
        if (text.length() <= limit) {
            return text;
        }
        return text.substring(0, limit - 1) + "…";
    }

    /** @return true for a state in which the server's process is up, so its player count means something. */
    static boolean running(ServerState state) {
        return state != ServerState.OFFLINE && state != ServerState.STOPPED && state != ServerState.CRASHED;
    }

    /** What happened, in words, for a state the server just moved to. The same words the game shows. */
    private static String describe(ServerState state) {
        switch (state) {
            case STARTING:
                return "is starting";
            case STARTED:
                return "started";
            case STOPPING:
                return "is stopping";
            case STOPPED:
                return "stopped";
            case CRASHED:
                return "crashed";
            case OFFLINE:
                return "went offline";
            case UNRESPONSIVE:
                return "is not responding";
            default:
                // A state added to the protocol later still shows something
                return "is " + state.name().toLowerCase(Locale.ROOT);
        }
    }

    /** The server id in upper case in a code span, with a space after it: {@code `[A5]` }. */
    static String tag(String server) {
        return "`[" + server.toUpperCase(Locale.ROOT) + "]` ";
    }

    /** Text from the game with Discord's formatting characters escaped, so it shows as typed. */
    public static String plain(String text) {
        return MarkdownSanitizer.escape(text);
    }
}
