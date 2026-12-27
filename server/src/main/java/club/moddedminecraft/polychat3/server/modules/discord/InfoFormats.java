package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.messages.MessageCreateBuilder;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;

/** Builds the bot's info message from what the config says and what the hub knows about the game servers. */
final class InfoFormats {
    /** What the info message says while the config gives it no text. Discord refuses an empty message. */
    static final String NO_TEXT = "No information yet.";
    /** The title of the embed that holds the list of servers. */
    static final String EMBED_TITLE = "Servers";

    // The dots before a server's state. Written as escapes so the file reads the same in any encoding
    /** Green circle emoji. */
    static final String GREEN = "\uD83D\uDFE2";
    /** Yellow circle emoji. */
    static final String YELLOW = "\uD83D\uDFE1";
    /** Orange circle emoji. */
    static final String ORANGE = "\uD83D\uDFE0";
    /** Red circle emoji. */
    static final String RED = "\uD83D\uDD34";
    /** White circle emoji. A black one can't be seen on Discord's dark theme. */
    static final String WHITE = "\u26AA";
    /** What stands between two facts on one line: a middle dot with a space on each side. */
    static final String SEP = " \u00B7 ";
    /** What stands before a heading in the list of servers, to make it bold and underlined. */
    static final String HEADING_START = "__**";
    /** What stands after a heading in the list of servers, closing {@link #HEADING_START}. */
    static final String HEADING_END = "**__";
    /** The most characters Discord takes as an embed's description, where the list of servers goes. */
    static final int MAX_LIST = 4096;

    private InfoFormats() {
    }

    /**
     * The info message: the config's lines of text, one under the other, and under them an embed with the list of
     * servers when the config lists any, coloured by {@link #colour}, and under that the config's link buttons. With no text and no server it
     * says {@link #NO_TEXT}. It pings nobody.
     *
     * @param text the lines from info_text, already checked to fit in one message.
     * @param listed the servers from info_servers, in the order to show them.
     * @param live every server the hub has heard from since it started, in any state.
     * @param downSince when each server that is down went down, by id, in seconds since the start of 1970.
     * @param links the buttons from info_links, in the order to show them; they go under the message, five to a row.
     */
    static MessageCreateData message(List<String> text, List<InfoServer> listed, List<S2CServerEntry> live,
            Map<String, Long> downSince, List<InfoLink> links) {
        String content = String.join("\n", text);
        String list = list(listed, live, downSince);
        if (content.trim().isEmpty() && list.isEmpty()) {
            content = NO_TEXT;
        }
        // The text may name a role or a person, but posting it must ping nobody
        MessageCreateBuilder message = new MessageCreateBuilder().setContent(content)
                .setAllowedMentions(Collections.emptySet());
        if (!list.isEmpty()) {
            List<S2CServerEntry> shown = new ArrayList<>();
            for (InfoServer server : listed) {
                // null for one the hub hasn't heard from, which colour counts as not running
                shown.add(find(live, server.getId()));
            }
            message.setEmbeds(new EmbedBuilder().setTitle(EMBED_TITLE).setColor(colour(shown)).setDescription(list)
                    .build());
        }
        // Discord refuses a row with no button in it, so with no link there are no rows at all
        if (!links.isEmpty()) {
            // partitionOf cuts the buttons into rows of five, the most Discord takes in one row
            message.setComponents(ActionRow.partitionOf(buttons(links)));
        }
        return message.build();
    }

    /**
     * The config's links as buttons, in the config's order. A link button only opens its web page; the bot hears
     * nothing when someone presses it.
     */
    static List<Button> buttons(List<InfoLink> links) {
        List<Button> buttons = new ArrayList<>();

        for (InfoLink link : links) {
            buttons.add(Button.link(link.getUrl(), link.getLabel()));
        }
        return buttons;
    }

    /**
     * What the info message says about one server, as two to four lines: its name and pack version; its state, with
     * the player count while it is up, how long ago it went down when that is known, and the address when there is
     * one; the players' names when someone is on; the note when the config gives one.
     *
     * @param listed the server's entry in the config.
     * @param live the server's entry from the hub, or null if the hub hasn't heard from it since it started.
     * @param names false to leave out the line of players' names.
     * @param since when the server went down, in seconds since the start of 1970, or null when that isn't known. A
     *        server the hub hasn't heard from has no such time.
     */
    static String server(InfoServer listed, S2CServerEntry live, boolean names, Long since) {
        StringBuilder text = new StringBuilder();
        // Line 1: the name in bold, then the pack version when the config gives one
        text.append("**").append(name(listed, live)).append("**");
        if (!listed.getPackVersion().isEmpty()) {
            text.append(" v").append(listed.getPackVersion());
        }
        // Line 2: the state, then the player count while the server is up or when it went down, then the address
        text.append('\n').append(state(live));
        boolean up = live != null && DiscordFormats.running(live.getState());
        if (up) {
            text.append(SEP).append(live.getPlayers().size()).append('/').append(live.getMaxPlayers())
                    .append(" players");
        }
        // When it went down, as a timestamp Discord shows as "5 minutes ago" and keeps counting by itself
        if (!up && since != null) {
            text.append(SEP).append("<t:").append(since).append(":R>");
        }
        String address = address(listed, live);
        // Between backticks, so it shows as code and is easy to copy
        if (!address.equals("")) {
            text.append(SEP).append('`').append(address).append('`');
        }
        // Line 3: who is on, when someone is
        if (names && up && !live.getPlayers().isEmpty()) {
            text.append('\n').append(names(live));
        }
        // Line 4: the note, when the config gives one
        if (!listed.getNote().equals("")) {
            text.append('\n').append(listed.getNote());
        }
        return text.toString();
    }

    /**
     * The list of servers as it goes in the info message: {@link #servers} with the players' names, or without
     * them when that is too long for Discord, so the counts stay. A list still too long is cut at
     * {@link #MAX_LIST}.
     */
    static String list(List<InfoServer> listed, List<S2CServerEntry> live, Map<String, Long> downSince) {
        String list = servers(listed, live, true, downSince);
        if (list.length() > MAX_LIST) {
            list = servers(listed, live, false, downSince);
        }
        return DiscordFormats.fit(list, MAX_LIST);
    }

    /**
     * The list of servers for the info message: every listed server's lines, in the config's order, with an empty
     * line between two servers. A heading such as {@code Minecraft 1.21.1} stands above each run of servers with
     * the same Minecraft version, which is the config's or else the one the server reports. Empty when the config
     * lists no server.
     *
     * @param listed the servers from the config, in the order to show them.
     * @param live every server the hub has heard from since it started, in any state.
     * @param names false to leave out the lines of players' names, which makes a long list shorter.
     * @param downSince when each server that is down went down, by id, in seconds since the start of 1970.
     */
    static String servers(List<InfoServer> listed, List<S2CServerEntry> live, boolean names,
            Map<String, Long> downSince) {
        StringBuilder text = new StringBuilder();
        // The Minecraft version of the server before this one, so a heading is added only when it changes
        String previous = "";
        for (InfoServer server : listed) {
            S2CServerEntry entry = find(live, server.getId());
            String version = minecraft(server, entry);
            // A new run of servers starts here: its heading
            if (!version.equals("") && !version.equals(previous)) {
                text.append(HEADING_START).append("Minecraft ").append(version).append(HEADING_END).append('\n');
            }
            // Two line breaks leave an empty line before the next server
            // The map gives null for a server with no time noted
            Long since = downSince.get(server.getId());
            text.append(server(server, entry, names, since)).append("\n\n");
            previous = version;
        }
        // The last server's two line breaks aren't wanted at the very end
        return text.toString().trim();
    }

    /**
     * The answer to /online: an embed that looks like the list in the info message, with every server the hub has
     * heard from since it started, in any state. The title says how many players are on in all, and the bar beside
     * it is coloured by {@link #colour}. Servers that are running come first. Each has its id in front of its name,
     * for the commands that take one.
     *
     * @param live every server the hub has heard from since it started, in the hub's order; not changed.
     */
    static MessageEmbed online(List<S2CServerEntry> live) {
        if (live.isEmpty()) {
            return new EmbedBuilder().setTitle(EMBED_TITLE).setDescription("No game server has connected yet.").build();
        }
        List<S2CServerEntry> sorted = new ArrayList<>(live);
        // false sorts before true, so the ones not running go last; within each half the hub's order stays
        sorted.sort(Comparator.comparing(server -> !DiscordFormats.running(server.getState())));
        StringBuilder text = new StringBuilder();
        int players = 0;
        for (S2CServerEntry server : sorted) {
            // Only the id: the name and the address are then the ones the server itself reports
            text.append(DiscordFormats.tag(server.getId()))
                    .append(server(new InfoServer(server.getId()), server, true, null)).append("\n\n");
            if (DiscordFormats.running(server.getState())) {
                players += server.getPlayers().size();
            }
        }
        String title = EMBED_TITLE + SEP + players + (players == 1 ? " player online" : " players online");
        return new EmbedBuilder().setTitle(title).setColor(colour(live))
                .setDescription(DiscordFormats.fit(text.toString().trim(), MAX_LIST)).build();
    }

    /**
     * The colour that sums up these servers: {@link Colours#GREEN} when every one is online, {@link Colours#RED} when none
     * is running, and {@link Colours#ORANGE} for anything between, also when one is starting or not responding.
     *
     * @param live at least one server; null in it stands for a server the hub hasn't heard from, which counts as
     *        not running.
     */
    static int colour(List<S2CServerEntry> live) {
        boolean allUp = true;
        boolean allDown = true;
        for (S2CServerEntry server : live) {
            if (server == null || server.getState() != ServerState.STARTED) {
                allUp = false;
            }
            if (server != null && DiscordFormats.running(server.getState())) {
                allDown = false;
            }
        }
        if (allUp) {
            return Colours.GREEN;
        }
        return allDown ? Colours.RED : Colours.ORANGE;
    }

    /** The name to show: the config's, else the one the server itself reports, else its id in capitals. */
    static String name(InfoServer listed, S2CServerEntry live) {
        if (!listed.getName().isEmpty()) {
            return listed.getName();
        }
        if (live != null && live.getName() != null && !live.getName().isEmpty()) {
            return DiscordFormats.plain(live.getName());
        }
        return listed.getId().toUpperCase(Locale.ROOT);
    }

    /** The address to show: the config's, else the one the server itself reports, else empty. */
    static String address(InfoServer listed, S2CServerEntry live) {
        if (!listed.getAddress().isEmpty()) {
            return listed.getAddress();
        }
        if (live != null && live.getAddress() != null) {
            // A backtick would end the code span the address is shown in
            return live.getAddress().replace("`", "");
        }
        return "";
    }

    /**
     * The Minecraft version to show a server under: the config's, else the one the server itself reports, else
     * empty. The reported one needs no escaping: the hub only keeps one that fits {@code Protocol.MINECRAFT}.
     */
    static String minecraft(InfoServer listed, S2CServerEntry live) {
        if (!listed.getMinecraft().isEmpty()) {
            return listed.getMinecraft();
        }
        if (live != null && live.getMinecraft() != null) {
            return live.getMinecraft();
        }
        return "";
    }

    /** The names of the players on a server, in the hub's order, with commas between them. */
    static String names(S2CServerEntry live) {
        List<String> names = new ArrayList<>();
        for (PlayerInfo player : live.getPlayers()) {
            names.add(DiscordFormats.plain(player.getName()));
        }
        return String.join(", ", names);
    }

    /**
     * Finds one server in what the hub knows about the game servers.
     *
     * @param live every server the hub has heard from since it started, in any state.
     * @param id the id of the server wanted.
     * @return that server's entry, or null if the hub hasn't heard from it since it started.
     */
    static S2CServerEntry find(List<S2CServerEntry> live, String id) {
        for (S2CServerEntry entry : live) {
            if (entry.getId().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    /**
     * A server's state as a coloured dot and a word, for example a green dot and "online". The word is always
     * there, so nobody has to tell the dots apart by colour.
     *
     * @param live the server's entry from the hub, or null if the hub hasn't heard from it since it started.
     */
    static String state(S2CServerEntry live) {
        if (live == null) {
            return WHITE + " not connected";
        }
        switch (live.getState()) {
            case STARTED:
                return GREEN + " online";
            case STARTING:
                return YELLOW + " starting";
            case STOPPING:
                return YELLOW + " stopping";
            case UNRESPONSIVE:
                return ORANGE + " not responding";
            case STOPPED:
                return RED + " stopped";
            case CRASHED:
                return RED + " crashed";
            case OFFLINE:
                return RED + " offline";
            default:
                // A state added to the protocol later still shows something
                return WHITE + " " + live.getState().name().toLowerCase(Locale.ROOT);
        }
    }
}
