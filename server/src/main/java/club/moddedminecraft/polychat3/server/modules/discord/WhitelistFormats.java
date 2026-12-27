package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import club.moddedminecraft.polychat3.core.Protocol;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.server.hub.WhitelistEntry;

/** Reads the names typed into /whitelist, and gives the lines the bot answers it with. */
final class WhitelistFormats {
    /** The most names one command takes, so the reply that repeats them fits in one message. */
    static final int MAX_NAMES = 50;
    /** The most characters of a game server's answer about one player that are shown. */
    private static final int MAX_ANSWER = 150;

    private WhitelistFormats() {
    }

    /** The names in what was typed, with spaces, commas or both between them. Empty when there are none. */
    static List<String> names(String typed) {
        List<String> names = new ArrayList<>();
        for (String name : typed.split("[\\s,]+")) {
            // A separator at the very start gives an empty text before it
            if (!name.isEmpty()) {
                names.add(name);
            }
        }
        return names;
    }

    /**
     * Why the names can't be used, or null when they can. A name that is not a Minecraft name is never repeated: it
     * may be far longer than one message holds. Its place in the list is given instead.
     */
    static String refused(List<String> names) {
        if (names.isEmpty()) {
            return "Give at least one Minecraft name.";
        }
        if (names.size() > MAX_NAMES) {
            return "That is " + names.size() + " names. Give at most " + MAX_NAMES + " at once.";
        }
        for (int i = 0; i < names.size(); i++) {
            if (!Protocol.PLAYER_NAME.matcher(names.get(i)).matches()) {
                return "Name " + (i + 1) + " is not a Minecraft name: 1 to 16 letters, digits and `_`. "
                        + "Nobody was changed.";
            }
        }
        return null;
    }

    /**
     * The reply once the hub has changed the list.
     *
     * @param added true for /whitelist add, false for /whitelist remove.
     * @param given how many names were typed.
     * @param changed the names that were added or removed.
     * @param servers how many game servers are running and were told.
     */
    static String done(boolean added, int given, List<String> changed, int servers) {
        String where = added ? " already on the whitelist." : " not on the whitelist.";
        if (changed.isEmpty()) {
            if (given == 1) {
                return "That player is" + where;
            }
            return added ? "All " + given + " are" + where : "None of the " + given + " is on the whitelist.";
        }
        List<String> shown = new ArrayList<>();
        for (String name : changed) {
            shown.add(DiscordFormats.plain(name));
        }
        String text = (added ? "Added to the whitelist: " : "Removed from the whitelist: ") + String.join(", ", shown);
        int same = given - changed.size();
        if (same > 0) {
            text += "\n" + same + (same == 1 ? " other was" : " others were") + where;
        }
        return text + "\n" + ModerationFormats.told(servers);
    }

    /**
     * What one game server refused, as the messages to post in order: a line with the server and how many, then one
     * line per player with what the server said. Empty when it refused nobody.
     *
     * @param server the game server's id.
     * @param names the players the server was asked about.
     * @param answers that server's answers, one for each name in the same order; each must be complete.
     */
    static List<String> refusals(String server, List<String> names, List<CompletableFuture<C2SCommandResult>> answers) {
        List<String> lines = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            String why = why(answers.get(i));
            if (why != null) {
                lines.add(DiscordFormats.plain(names.get(i)) + ": " + why);
            }
        }
        if (lines.isEmpty()) {
            return Collections.emptyList();
        }
        return ModerationFormats.pack(DiscordFormats.tag(server) + "did not do it for " + lines.size() + " of "
                + names.size() + ":", lines);
    }

    /** Why a game server did not do what it was asked, on one line, or null when it did. */
    private static String why(CompletableFuture<C2SCommandResult> answer) {
        String why;
        try {
            C2SCommandResult result = answer.join();
            if (result.isOk()) {
                return null;
            }
            why = result.getOutput();
        } catch (CompletionException e) {
            why = String.valueOf(e.getCause().getMessage());
        }
        String line = why.trim().replaceAll("\\s+", " ");
        return line.isEmpty() ? "no reason given" : DiscordFormats.plain(DiscordFormats.fit(line, MAX_ANSWER));
    }

    /**
     * The reply to /whitelist list, as the messages to post in order: how many players are on it, then one line per
     * player with the date and who added them. Players who were removed since are left out. Split and capped as
     * {@link ModerationFormats#banList} is, and with the same rule for whoever posts it: allow no mentions.
     */
    static List<String> list(List<WhitelistEntry> entries) {
        List<String> lines = new ArrayList<>();
        for (WhitelistEntry entry : entries) {
            if (!entry.isRemoved()) {
                lines.add(DiscordFormats.plain(entry.getName()) + " (<t:" + entry.getAt() + ":d>, "
                        + ModerationFormats.from(entry.getBy()) + ")");
            }
        }
        if (lines.isEmpty()) {
            return Collections.singletonList("Nobody is on the whitelist.");
        }
        return ModerationFormats.pack(lines.size() == 1 ? "1 player is on the whitelist:"
                : lines.size() + " players are on the whitelist:", lines);
    }
}
