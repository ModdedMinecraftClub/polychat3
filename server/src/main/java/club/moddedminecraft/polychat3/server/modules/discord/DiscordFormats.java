package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

import net.dv8tion.jda.api.utils.MarkdownSanitizer;

/**
 * The lines the bot posts in Discord for what happens on the game servers. Names and chat from the game are
 * escaped, so nothing a player types turns into Discord formatting.
 */
final class DiscordFormats {
    /** The most characters Discord takes in one message. */
    static final int MESSAGE_LIMIT = 2000;
    /** The most messages one command's output is spread over. */
    static final int MAX_MESSAGES = 5;
    /**
     * The most characters of a reason a reply to /reload shows. Escaping can double a text's length, so this keeps
     * the reply inside {@link #MESSAGE_LIMIT}.
     */
    static final int MAX_REASON = 900;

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
        if (text.length() > MESSAGE_LIMIT) {
            text.setLength(MESSAGE_LIMIT - 1);
            text.append('…');
        }
        return text.toString();
    }

    /**
     * The reply when a game server answered a command, as the messages to post in order. The first starts with a
     * line such as {@code `[A5]` tps:}, or {@code `[A5]` tps (error):} when the server said it failed, then the
     * output in a code block. Output too long for one message carries on in the next ones, each its own code block
     * and cut between lines where it can be. Past {@link #MAX_MESSAGES} the rest is dropped. The last message says
     * so when output was dropped, here or by the server itself. No message is longer than Discord's
     * {@link #MESSAGE_LIMIT}.
     */
    static List<String> commandMessages(String server, String name, boolean ok, String output, boolean truncated) {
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
     * The reply to /reload when the config that was read is in use.
     *
     * @param needRestart the names of the settings that changed in the file but are only used after the hub is
     *        restarted; empty when there are none.
     */
    static String reloaded(List<String> needRestart) {
        String text = "Config reloaded. The info message, if there is one, follows at its next refresh.";
        if (needRestart.isEmpty()) {
            return text;
        }
        return text + "\nChanged, but only used after a restart of the hub: `" + String.join("`, `", needRestart)
                + "`.";
    }

    /**
     * The reply to /reload when the config file was refused or couldn't be read. A long reason is cut at
     * {@link #MAX_REASON}.
     *
     * @param reason why, or null when the error gave none.
     */
    static String reloadFailed(String reason) {
        String why = reason == null ? "no reason given" : reason;
        if (why.length() > MAX_REASON) {
            why = why.substring(0, MAX_REASON);
        }
        return "Config not reloaded, the old one stays in use: " + plain(why);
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
    private static String tag(String server) {
        return "`[" + server.toUpperCase(Locale.ROOT) + "]` ";
    }

    /** Text from the game with Discord's formatting characters escaped, so it shows as typed. */
    static String plain(String text) {
        return MarkdownSanitizer.escape(text);
    }
}
