package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import club.moddedminecraft.polychat3.server.hub.Ban;
import club.moddedminecraft.polychat3.server.hub.Warn;

/**
 * The lines the bot answers /ban, /unban, /bans, /warn and /warnings with. What a game server itself answers to a ban
 * or an unban is shown by {@link DiscordFormats#commandMessages}, as for /exec.
 */
public final class ModerationFormats {
    /** Characters kept free in each message of a list for the note that says how many lines were left out. */
    private static final int MORE_ROOM = 30;

    private ModerationFormats() {
    }

    /**
     * The reply when what was typed as a player can't be a Minecraft name. It doesn't repeat what was typed, which
     * may be far longer than one message holds.
     */
    public static String notAName() {
        return "That is not a Minecraft name: 1 to 16 letters, digits and `_`.";
    }

    /** The reply when what was typed as a reason can't be used. It doesn't repeat what was typed either. */
    public static String notAReason() {
        return "That reason can't be used: it must be 1 to 200 characters and hold no `@`.";
    }

    /** The reply when what was typed as a duration can't be one. It doesn't repeat what was typed either. */
    static String notADuration() {
        return "That is not a duration: a number and `m`, `h`, `d` or `w`, for example `12h` or `7d`. "
                + "Leave it out for good.";
    }

    /**
     * The reply to /ban once the hub has done it.
     *
     * @param name the player's Minecraft name, which the hub accepted.
     * @param reason why, which the hub accepted.
     * @param expires when the ban ends, or when the one they already had does, in seconds since the start of 1970;
     *        null for never.
     * @param changed false if the player was banned already.
     * @param servers how many game servers are running and were told to ban the player; each one's own answer
     *        follows in a message of its own.
     */
    static String banDone(String name, String reason, Long expires, boolean changed, int servers) {
        String until = expires == null ? "" : " until <t:" + expires + ":f>";
        if (!changed) {
            return DiscordFormats.plain(name) + " is already banned" + until + ".";
        }
        return "Banned " + DiscordFormats.plain(name) + until + ": " + DiscordFormats.plain(reason) + "\n"
                + told(servers);
    }

    /**
     * The reply to /unban once the hub has done it.
     *
     * @param name the player's Minecraft name, which the hub accepted.
     * @param changed false if the player wasn't banned.
     * @param servers how many game servers are running and were told to unban the player.
     */
    static String unbanDone(String name, boolean changed, int servers) {
        if (!changed) {
            return DiscordFormats.plain(name) + " is not banned.";
        }
        return "Unbanned " + DiscordFormats.plain(name) + ".\n" + told(servers);
    }

    /**
     * The reply to /bans, as the messages to post in order: a line saying how many players are banned, then one
     * line per player in the order of the list, such as {@code Steve: griefing spawn (<t:1700000000:d>, by <@42>)}.
     * Discord shows the first part in brackets as a date and the second as the name of the person who ran /ban; a
     * ban made in a game or from a console says so instead. Players who were unbanned since are left out. A list
     * too long for one message carries on in the next ones, never cut inside a line. Past
     * {@link DiscordFormats#MAX_MESSAGES} the rest is dropped and the last message says how many.
     *
     * <p>A line can hold {@code <@id>}, so whoever posts these must allow no mentions, or the person is pinged.
     *
     * @param bans the hub's whole ban list, with the entries that are pardoned.
     */
    static List<String> banList(List<Ban> bans) {
        List<String> lines = new ArrayList<>();
        for (Ban ban : bans) {
            if (!ban.isPardoned()) {
                lines.add(line(ban));
            }
        }
        if (lines.isEmpty()) {
            return Collections.singletonList("Nobody is banned.");
        }
        return pack(lines.size() == 1 ? "1 player is banned:" : lines.size() + " players are banned:", lines);
    }

    /**
     * The reply to /warn once the hub has recorded it.
     *
     * @param name the player's Minecraft name, which the hub accepted.
     * @param reason why, which the hub accepted.
     * @param server the id of the game server that was asked to show the player the warn, or null when they are on
     *        none and so see it when they next join.
     */
    static String warnDone(String name, String reason, String server) {
        String warned = "Warned " + DiscordFormats.plain(name) + ": " + DiscordFormats.plain(reason) + "\n";
        if (server == null) {
            return warned + "They are on no game server now. They are told when they next join one.";
        }
        return warned + DiscordFormats.tag(server) + "was asked to tell them now.";
    }

    /**
     * The reply to /warnings, as the messages to post in order: a line saying how many warns the player has, then
     * one line per warn in the order of the list, such as {@code <t:1700000000:d>: spamming chat (by <@42>)}. A
     * warn the player hasn't been shown yet says so. Split and capped as {@link #banList} is, and with the same
     * rule for whoever posts it: allow no mentions.
     *
     * @param name the player's Minecraft name, as it was typed.
     * @param warns every warn that player was given.
     */
    static List<String> warningList(String name, List<Warn> warns) {
        if (warns.isEmpty()) {
            return Collections.singletonList(DiscordFormats.plain(name) + " has no warns.");
        }
        List<String> lines = new ArrayList<>();
        for (Warn warn : warns) {
            lines.add("<t:" + warn.getAt() + ":d>: " + DiscordFormats.plain(warn.getReason()) + " ("
                    + from(warn.getBy()) + (warn.isTold() ? "" : ", not told yet") + ")");
        }
        String count = warns.size() == 1 ? " has 1 warn:" : " has " + warns.size() + " warns:";
        return pack(DiscordFormats.plain(name) + count, lines);
    }

    /**
     * A first line and the lines under it, in as few messages as hold them, none longer than Discord allows and none
     * cut inside a line. Past {@link DiscordFormats#MAX_MESSAGES} the rest is dropped and the last message says how
     * many lines that was.
     */
    static List<String> pack(String first, List<String> lines) {
        // Every message leaves room for the note that says how many were dropped
        int limit = DiscordFormats.MESSAGE_LIMIT - MORE_ROOM;
        List<String> messages = new ArrayList<>();
        StringBuilder message = new StringBuilder(first);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (message.length() + 1 + line.length() <= limit) {
                message.append('\n').append(line);
                continue;
            }
            if (messages.size() == DiscordFormats.MAX_MESSAGES - 1) {
                message.append("\n… and ").append(lines.size() - i).append(" more.");
                break;
            }
            messages.add(message.toString());
            message = new StringBuilder(line);
        }
        messages.add(message.toString());
        return messages;
    }

    /** One banned player's line in the /bans list: name, reason, the date, where the ban came from and when it ends, if it does. */
    private static String line(Ban ban) {
        return DiscordFormats.plain(ban.getName()) + ": " + DiscordFormats.plain(ban.getReason()) + " (<t:"
                + ban.getAt() + ":d>, " + from(ban.getBy())
                + (ban.getExpires() == null ? "" : ", until <t:" + ban.getExpires() + ":f>") + ")";
    }

    /**
     * Where an entry of one of the hub's lists came from, for /bans, /warnings and /whitelist list. Only text made of digits alone, as a Discord user id is, goes into
     * a mention; anything else is never repeated, since a game server sent it.
     */
    static String from(String by) {
        if (by != null && by.matches("\\d{1,20}")) {
            return "by <@" + by + ">";
        }
        return "console".equals(by) ? "from a console" : "in game";
    }

    /** Who was told, and that a server that isn't running now catches up by itself. */
    static String told(int servers) {
        if (servers == 0) {
            return "No game server is running. Each one is told when it starts.";
        }
        String count = servers == 1 ? "1 game server" : servers + " game servers";
        return "Told " + count + ". One that isn't running is told when it starts.";
    }
}
