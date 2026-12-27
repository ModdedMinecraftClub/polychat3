package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;

import club.moddedminecraft.polychat3.core.payloads.PlayerInfo;
import club.moddedminecraft.polychat3.core.payloads.ServerState;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;

import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.components.buttons.ButtonStyle;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;

/** What the info message says for a given config. */
class InfoFormatsTest {
    /** No server has a time noted for when it went down. */
    private static final Map<String, Long> NO_TIMES = Collections.emptyMap();
    /** The config gives no link buttons. */
    private static final List<InfoLink> NO_LINKS = Collections.emptyList();

    /** The info message for a config with these lines of text and no listed server. */
    private static MessageCreateData textOnly(List<String> text) {
        return InfoFormats.message(text, Collections.emptyList(), Collections.emptyList(), NO_TIMES, NO_LINKS);
    }

    @Test
    void theLinesOfTextStandOneUnderTheOther() {
        MessageCreateData message = textOnly(Arrays.asList("Welcome", "Rules: <https://example.com>"));
        assertEquals("Welcome\nRules: <https://example.com>", message.getContent());
    }

    @Test
    void anEmptyLineBetweenTwoLinesIsKept() {
        MessageCreateData message = textOnly(Arrays.asList("Welcome", "", "Rules"));
        assertEquals("Welcome\n\nRules", message.getContent());
    }

    @Test
    void noTextShowsThePlaceholder() {
        // Discord refuses a message with nothing in it
        assertEquals(InfoFormats.NO_TEXT, textOnly(Collections.emptyList()).getContent());
    }

    @Test
    void onlyBlankLinesShowThePlaceholder() {
        assertEquals(InfoFormats.NO_TEXT, textOnly(Arrays.asList("", "  ", "")).getContent());
    }

    /** A server as the hub reports it: named "Name of id", at id.example.com, 40 players at most. */
    private static S2CServerEntry entry(String id, ServerState state, String... players) {
        List<PlayerInfo> online = new ArrayList<>();
        for (String player : players) {
            online.add(new PlayerInfo(player, "069a79f4-44e9-4726-a5be-fca90e38aaf5"));
        }
        return new S2CServerEntry(id, "Name of " + id, "yellow", id + ".example.com", 40, "", "", state, online);
    }

    /** One entry of info_servers, read from JSON as the config is. */
    private static InfoServer listed(String json) {
        return new Gson().fromJson(json, InfoServer.class);
    }

    private static final String A5 = "{\"id\":\"a5\",\"name\":\"All the Mods 5\",\"address\":\"play.example.com\","
            + "\"minecraft\":\"1.15.2\",\"pack_version\":\"1.56\",\"note\":\"Resets every three months\"}";

    @Test
    void aServerWithPlayersShowsFourLines() {
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.GREEN + " online" + InfoFormats.SEP + "2/40 players" + InfoFormats.SEP
                + "`play.example.com`\n"
                + "Steve, Alex\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), entry("a5", ServerState.STARTED, "Steve", "Alex"), true, null));
    }

    @Test
    void anEmptyServerShowsItsCountButNoLineOfNames() {
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.GREEN + " online" + InfoFormats.SEP + "0/40 players" + InfoFormats.SEP
                + "`play.example.com`\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), entry("a5", ServerState.STARTED), true, null));
    }

    @Test
    void aServerThatIsDownKeepsItsAddressAndNoteButShowsNoPlayers() {
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.RED + " offline" + InfoFormats.SEP + "`play.example.com`\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), entry("a5", ServerState.OFFLINE), true, null));
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.RED + " crashed" + InfoFormats.SEP + "`play.example.com`\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), entry("a5", ServerState.CRASHED), true, null));
    }

    @Test
    void aServerThatIsDownShowsWhenItWentDownBeforeItsAddress() {
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.RED + " offline" + InfoFormats.SEP + "<t:1764259200:R>" + InfoFormats.SEP
                + "`play.example.com`\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), entry("a5", ServerState.OFFLINE), true, 1764259200L));
        // With no address the time ends the line
        assertEquals("**A5**\n" + InfoFormats.RED + " crashed" + InfoFormats.SEP + "<t:60:R>",
                InfoFormats.server(listed("{\"id\":\"a5\",\"address\":\"\"}"),
                        new S2CServerEntry("a5", "", "yellow", null, 40, "", "", ServerState.CRASHED,
                                Collections.emptyList()),
                        true, 60L));
    }

    @Test
    void aServerThatIsUpShowsNoTimeEvenWhenOneIsGiven() {
        String up = InfoFormats.server(listed(A5), entry("a5", ServerState.STARTED, "Steve"), true, null);
        assertEquals(up, InfoFormats.server(listed(A5), entry("a5", ServerState.STARTED, "Steve"), true, 60L));
        // A server that doesn't respond hasn't gone down
        String quiet = InfoFormats.server(listed(A5), entry("a5", ServerState.UNRESPONSIVE), true, null);
        assertEquals(quiet, InfoFormats.server(listed(A5), entry("a5", ServerState.UNRESPONSIVE), true, 60L));
    }

    @Test
    void eachServerInTheListShowsItsOwnTime() {
        List<InfoServer> listed = Arrays.asList(listed("{\"id\":\"a5\"}"), listed("{\"id\":\"gtnh\"}"),
                listed("{\"id\":\"moni\"}"));
        List<S2CServerEntry> live = Arrays.asList(entry("a5", ServerState.OFFLINE),
                entry("gtnh", ServerState.CRASHED), entry("moni", ServerState.STOPPED));
        Map<String, Long> downSince = new HashMap<>();
        downSince.put("a5", 100L);
        downSince.put("gtnh", 200L);
        // moni has no time noted, so it shows none
        assertEquals(InfoFormats.server(listed.get(0), live.get(0), true, 100L) + "\n\n"
                + InfoFormats.server(listed.get(1), live.get(1), true, 200L) + "\n\n"
                + InfoFormats.server(listed.get(2), live.get(2), true, null),
                InfoFormats.servers(listed, live, true, downSince));
    }

    @Test
    void aServerTheHubHasNotHeardFromShowsWhatTheConfigSays() {
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.WHITE + " not connected" + InfoFormats.SEP + "`play.example.com`\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), null, true, null));
    }

    @Test
    void anEntryWithOnlyAnIdShowsTwoLines() {
        assertEquals("**A5**\n" + InfoFormats.WHITE + " not connected",
                InfoFormats.server(listed("{\"id\":\"a5\"}"), null, true, null));
        // The name, address and limit then come from the server itself
        assertEquals("**Name of a5**\n"
                + InfoFormats.YELLOW + " starting" + InfoFormats.SEP + "0/40 players" + InfoFormats.SEP
                + "`a5.example.com`",
                InfoFormats.server(listed("{\"id\":\"a5\"}"), entry("a5", ServerState.STARTING), true, null));
    }

    /** What server() says about a listed server with only an id that the hub hasn't heard from. */
    private static String notConnected(String id) {
        return "**" + id.toUpperCase(Locale.ROOT) + "**\n" + InfoFormats.WHITE + " not connected";
    }

    private static String heading(String version) {
        return InfoFormats.HEADING_START + "Minecraft " + version + InfoFormats.HEADING_END + "\n";
    }

    @Test
    void noListedServerGivesAnEmptyList() {
        assertEquals("", InfoFormats.servers(Collections.emptyList(), Collections.emptyList(), true, NO_TIMES));
        assertEquals("", InfoFormats.servers(Collections.emptyList(),
                Collections.singletonList(entry("a5", ServerState.STARTED)), true, NO_TIMES));
    }

    @Test
    void serversOfOneVersionShareOneHeadingWithAnEmptyLineBetweenThem() {
        List<InfoServer> listed = Arrays.asList(listed("{\"id\":\"atm10\",\"minecraft\":\"1.21.1\"}"),
                listed("{\"id\":\"moni\",\"minecraft\":\"1.21.1\"}"));
        assertEquals(heading("1.21.1") + notConnected("atm10") + "\n\n" + notConnected("moni"),
                InfoFormats.servers(listed, Collections.emptyList(), true, NO_TIMES));
    }

    @Test
    void aNewHeadingStandsWhereverTheVersionChanges() {
        List<InfoServer> listed = Arrays.asList(listed("{\"id\":\"atm10\",\"minecraft\":\"1.21.1\"}"),
                listed("{\"id\":\"stacia\",\"minecraft\":\"1.19.2\"}"),
                listed("{\"id\":\"e2e\",\"minecraft\":\"1.19.2\"}"),
                listed("{\"id\":\"gtnh\",\"minecraft\":\"1.7.10\"}"));
        assertEquals(heading("1.21.1") + notConnected("atm10") + "\n\n"
                + heading("1.19.2") + notConnected("stacia") + "\n\n" + notConnected("e2e") + "\n\n"
                + heading("1.7.10") + notConnected("gtnh"),
                InfoFormats.servers(listed, Collections.emptyList(), true, NO_TIMES));
    }

    @Test
    void theHeadingIsTheMinecraftVersionNotThePackVersion() {
        List<InfoServer> listed = Arrays.asList(
                listed("{\"id\":\"atm10\",\"minecraft\":\"1.21.1\",\"pack_version\":\"5.4\"}"),
                listed("{\"id\":\"moni\",\"minecraft\":\"1.21.1\",\"pack_version\":\"0.13\"}"));
        assertEquals(heading("1.21.1") + "**ATM10** v5.4\n" + InfoFormats.WHITE + " not connected\n\n"
                + "**MONI** v0.13\n" + InfoFormats.WHITE + " not connected",
                InfoFormats.servers(listed, Collections.emptyList(), true, NO_TIMES));
    }

    @Test
    void serversWithoutAVersionGetNoHeading() {
        List<InfoServer> listed = Arrays.asList(listed("{\"id\":\"lobby\"}"), listed("{\"id\":\"hub\"}"));
        assertEquals(notConnected("lobby") + "\n\n" + notConnected("hub"),
                InfoFormats.servers(listed, Collections.emptyList(), true, NO_TIMES));
    }

    /** A server as {@link #entry} gives it, that has also reported its Minecraft version. */
    private static S2CServerEntry reporting(String id, String minecraft) {
        return new S2CServerEntry(id, "Name of " + id, "yellow", id + ".example.com", 40, "forge", minecraft,
                ServerState.STARTED, Collections.emptyList());
    }

    @Test
    void aServerWithNoVersionInTheConfigIsHeadedByTheOneItReports() {
        List<InfoServer> listed = Arrays.asList(listed("{\"id\":\"gtnh\"}"), listed("{\"id\":\"e2e\"}"),
                listed("{\"id\":\"lobby\"}"));
        List<S2CServerEntry> live = Arrays.asList(reporting("gtnh", "1.7.10"), reporting("e2e", "1.12"),
                entry("lobby", ServerState.STARTED));
        assertEquals(heading("1.7.10") + InfoFormats.server(listed.get(0), live.get(0), true, null) + "\n\n"
                + heading("1.12") + InfoFormats.server(listed.get(1), live.get(1), true, null) + "\n\n"
                + InfoFormats.server(listed.get(2), live.get(2), true, null),
                InfoFormats.servers(listed, live, true, NO_TIMES));
    }

    @Test
    void theConfigsVersionWinsOverTheReportedOne() {
        InfoServer listed = listed("{\"id\":\"gtnh\",\"minecraft\":\"1.7.10\"}");
        assertEquals("1.7.10", InfoFormats.minecraft(listed, reporting("gtnh", "1.12")));
        assertEquals("1.7.10", InfoFormats.minecraft(listed, null));
    }

    @Test
    void theReportedVersionIsUsedOnlyWhenThereIsOne() {
        InfoServer listed = listed("{\"id\":\"gtnh\"}");
        assertEquals("1.12", InfoFormats.minecraft(listed, reporting("gtnh", "1.12")));
        assertEquals("", InfoFormats.minecraft(listed, entry("gtnh", ServerState.STARTING)), "none reported yet");
        assertEquals("", InfoFormats.minecraft(listed, null), "never connected");
    }

    @Test
    void eachListedServerShowsItsOwnEntryFromTheHub() {
        List<InfoServer> listed = Arrays.asList(listed("{\"id\":\"a5\"}"), listed("{\"id\":\"gtnh\"}"));
        // The hub's order differs from the config's, and it knows a server the config doesn't list
        List<S2CServerEntry> live = Arrays.asList(entry("gtnh", ServerState.STARTED, "Steve"),
                entry("test", ServerState.STARTED), entry("a5", ServerState.OFFLINE));
        assertEquals(InfoFormats.server(listed.get(0), live.get(2), true, null) + "\n\n"
                + InfoFormats.server(listed.get(1), live.get(0), true, null),
                InfoFormats.servers(listed, live, true, NO_TIMES));
    }

    @Test
    void theNamesCanBeLeftOutAndTheCountStays() {
        assertEquals("**All the Mods 5** v1.56\n"
                + InfoFormats.GREEN + " online" + InfoFormats.SEP + "2/40 players" + InfoFormats.SEP
                + "`play.example.com`\n"
                + "Resets every three months",
                InfoFormats.server(listed(A5), entry("a5", ServerState.STARTED, "Steve", "Alex"), false, null));
    }

    /** Adds forty servers to listed and gives them twenty-five players each: too long with the names. */
    private static List<S2CServerEntry> busy(List<InfoServer> listed) {
        String[] players = new String[25];
        Arrays.fill(players, "SixteenLetterName");
        List<S2CServerEntry> live = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            listed.add(listed("{\"id\":\"s" + i + "\"}"));
            live.add(entry("s" + i, ServerState.STARTED, players));
        }
        return live;
    }

    @Test
    void aListThatFitsKeepsTheNames() {
        List<InfoServer> listed = Collections.singletonList(listed("{\"id\":\"a5\"}"));
        List<S2CServerEntry> live = Collections.singletonList(entry("a5", ServerState.STARTED, "Steve"));
        assertEquals(InfoFormats.servers(listed, live, true, NO_TIMES), InfoFormats.list(listed, live, NO_TIMES));
        assertTrue(InfoFormats.list(listed, live, NO_TIMES).contains("Steve"));
    }

    @Test
    void aListTooLongForDiscordDropsTheNamesAndKeepsTheCounts() {
        List<InfoServer> listed = new ArrayList<>();
        List<S2CServerEntry> live = busy(listed);
        assertTrue(InfoFormats.servers(listed, live, true, NO_TIMES).length() > InfoFormats.MAX_LIST);
        String list = InfoFormats.list(listed, live, NO_TIMES);
        assertEquals(InfoFormats.servers(listed, live, false, NO_TIMES), list);
        assertTrue(list.length() <= InfoFormats.MAX_LIST);
        assertTrue(list.contains("25/40 players"));
        assertFalse(list.contains("SixteenLetterName"));
    }

    @Test
    void aListStillTooLongIsCutAtTheLimit() {
        List<InfoServer> listed = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            listed.add(listed("{\"id\":\"s" + i + "\",\"note\":\"A note that takes up some room\"}"));
        }
        String list = InfoFormats.list(listed, Collections.emptyList(), NO_TIMES);
        assertEquals(InfoFormats.MAX_LIST, list.length());
        assertTrue(list.endsWith("…"));
    }

    @Test
    void findGivesTheEntryWithThatId() {
        S2CServerEntry a5 = entry("a5", ServerState.STARTED);
        S2CServerEntry gtnh = entry("gtnh", ServerState.OFFLINE);
        assertSame(gtnh, InfoFormats.find(Arrays.asList(a5, gtnh), "gtnh"));
        assertSame(a5, InfoFormats.find(Arrays.asList(a5, gtnh), "a5"));
    }

    @Test
    void findGivesNullForAServerTheHubHasNotHeardFrom() {
        assertNull(InfoFormats.find(Collections.emptyList(), "a5"));
        // An id that only starts the same is another server
        assertNull(InfoFormats.find(Collections.singletonList(entry("a55", ServerState.STARTED)), "a5"));
    }

    @Test
    void theNameIsTheConfigsThenTheServersOwnThenTheId() {
        S2CServerEntry live = entry("a5", ServerState.STARTED);
        assertEquals("All the Mods 5", InfoFormats.name(listed("{\"id\":\"a5\",\"name\":\"All the Mods 5\"}"), live));
        assertEquals("Name of a5", InfoFormats.name(listed("{\"id\":\"a5\"}"), live));
        assertEquals("A5", InfoFormats.name(listed("{\"id\":\"a5\"}"), null));
    }

    @Test
    void aNameTheServerReportsCannotFormatTheMessage() {
        S2CServerEntry live = new S2CServerEntry("a5", "**Loud** server", "yellow", "", 40, "", "",
                ServerState.STARTED, Collections.emptyList());
        assertEquals("\\*\\*Loud\\*\\* server", InfoFormats.name(listed("{\"id\":\"a5\"}"), live));
    }

    @Test
    void theAddressIsTheConfigsThenTheServersOwnThenEmpty() {
        S2CServerEntry live = entry("a5", ServerState.STARTED);
        assertEquals("play.example.com",
                InfoFormats.address(listed("{\"id\":\"a5\",\"address\":\"play.example.com\"}"), live));
        assertEquals("a5.example.com", InfoFormats.address(listed("{\"id\":\"a5\"}"), live));
        assertEquals("", InfoFormats.address(listed("{\"id\":\"a5\"}"), null));
    }

    @Test
    void anAddressTheServerReportsCannotEndItsCodeSpan() {
        S2CServerEntry live = new S2CServerEntry("a5", "A5", "yellow", "a5.example.com` **hi**", 40, "", "",
                ServerState.STARTED, Collections.emptyList());
        assertEquals("a5.example.com **hi**", InfoFormats.address(listed("{\"id\":\"a5\"}"), live));
    }

    @Test
    void namesStandInTheHubsOrderWithCommasAndShowAsTyped() {
        assertEquals("Steve, Alex", InfoFormats.names(entry("a5", ServerState.STARTED, "Steve", "Alex")));
        assertEquals("\\*\\*Loud\\*\\*", InfoFormats.names(entry("a5", ServerState.STARTED, "**Loud**")));
    }

    @Test
    void aServerTheHubHasNotHeardFromIsNotConnected() {
        assertEquals(InfoFormats.WHITE + " not connected", InfoFormats.state(null));
    }

    @Test
    void everyStateHasADotAndAWord() {
        assertEquals(InfoFormats.GREEN + " online", InfoFormats.state(entry("a5", ServerState.STARTED)));
        assertEquals(InfoFormats.YELLOW + " starting", InfoFormats.state(entry("a5", ServerState.STARTING)));
        assertEquals(InfoFormats.YELLOW + " stopping", InfoFormats.state(entry("a5", ServerState.STOPPING)));
        assertEquals(InfoFormats.ORANGE + " not responding",
                InfoFormats.state(entry("a5", ServerState.UNRESPONSIVE)));
        assertEquals(InfoFormats.RED + " stopped", InfoFormats.state(entry("a5", ServerState.STOPPED)));
        assertEquals(InfoFormats.RED + " crashed", InfoFormats.state(entry("a5", ServerState.CRASHED)));
        assertEquals(InfoFormats.RED + " offline", InfoFormats.state(entry("a5", ServerState.OFFLINE)));
    }

    @Test
    void theListOfServersGoesInAnEmbedUnderTheText() {
        List<InfoServer> listed = Arrays.asList(listed(A5), listed("{\"id\":\"gtnh\"}"));
        List<S2CServerEntry> live = Collections.singletonList(entry("a5", ServerState.STARTED, "Steve"));
        MessageCreateData message = InfoFormats.message(Collections.singletonList("Welcome"), listed, live,
                NO_TIMES, NO_LINKS);
        assertEquals("Welcome", message.getContent());
        assertEquals(1, message.getEmbeds().size());
        assertEquals(InfoFormats.EMBED_TITLE, message.getEmbeds().get(0).getTitle());
        assertEquals(InfoFormats.list(listed, live, NO_TIMES), message.getEmbeds().get(0).getDescription());
        assertTrue(message.getAllowedMentions().isEmpty());
    }

    @Test
    void withNoListedServerThereIsNoEmbed() {
        MessageCreateData message = InfoFormats.message(Collections.singletonList("Welcome"),
                Collections.emptyList(), Collections.singletonList(entry("a5", ServerState.STARTED)), NO_TIMES,
                NO_LINKS);
        assertEquals("Welcome", message.getContent());
        assertTrue(message.getEmbeds().isEmpty());
    }

    @Test
    void aListWithoutTextNeedsNoPlaceholder() {
        MessageCreateData message = InfoFormats.message(Collections.emptyList(),
                Collections.singletonList(listed("{\"id\":\"a5\"}")), Collections.emptyList(), NO_TIMES, NO_LINKS);
        assertEquals("", message.getContent());
        assertEquals(1, message.getEmbeds().size());
    }

    /** The text InfoPanel compares to tell whether a message differs from the one showing. */
    private static String key(MessageCreateData message) {
        return message.toData().toString();
    }

    @Test
    void theSameInputBuiltTwiceComparesEqualSoNothingIsSentAgain() {
        List<String> text = Collections.singletonList("Welcome");
        List<InfoServer> listed = Arrays.asList(listed(A5), listed("{\"id\":\"gtnh\"}"));
        assertEquals(
                key(InfoFormats.message(text, listed, Arrays.asList(entry("a5", ServerState.STARTED, "Steve")),
                        NO_TIMES, NO_LINKS)),
                key(InfoFormats.message(text, listed, Arrays.asList(entry("a5", ServerState.STARTED, "Steve")),
                        NO_TIMES, NO_LINKS)));
        assertEquals(key(InfoFormats.message(text, listed, Collections.emptyList(), NO_TIMES, NO_LINKS)),
                key(InfoFormats.message(text, listed, Collections.emptyList(), NO_TIMES, NO_LINKS)));
    }

    @Test
    void anyChangeTheMessageShowsComparesDifferent() {
        List<String> text = Collections.singletonList("Welcome");
        List<InfoServer> listed = Arrays.asList(listed(A5), listed("{\"id\":\"gtnh\"}"));
        String one = key(InfoFormats.message(text, listed,
                Arrays.asList(entry("a5", ServerState.STARTED, "Steve")), NO_TIMES, NO_LINKS));
        // One more player
        assertNotEquals(one, key(InfoFormats.message(text, listed,
                Arrays.asList(entry("a5", ServerState.STARTED, "Steve", "Alex")), NO_TIMES, NO_LINKS)));
        // Another state
        assertNotEquals(one, key(InfoFormats.message(text, listed,
                Arrays.asList(entry("a5", ServerState.STOPPING, "Steve")), NO_TIMES, NO_LINKS)));
        // Another line of text
        assertNotEquals(one, key(InfoFormats.message(Collections.singletonList("Hello"), listed,
                Arrays.asList(entry("a5", ServerState.STARTED, "Steve")), NO_TIMES, NO_LINKS)));
    }

    @Test
    void theTimeAServerWentDownIsInTheMessageAndStaysTheSameUntilItChanges() {
        List<String> text = Collections.singletonList("Welcome");
        List<InfoServer> listed = Collections.singletonList(listed(A5));
        List<S2CServerEntry> live = Collections.singletonList(entry("a5", ServerState.OFFLINE));
        MessageCreateData message = InfoFormats.message(text, listed, live, Collections.singletonMap("a5", 100L),
                NO_LINKS);
        assertTrue(message.getEmbeds().get(0).getDescription().contains("<t:100:R>"));
        // The same time builds the same message, so a refresh sends nothing while the server stays down
        assertEquals(key(message),
                key(InfoFormats.message(text, listed, live, Collections.singletonMap("a5", 100L), NO_LINKS)));
        assertNotEquals(key(message),
                key(InfoFormats.message(text, listed, live, Collections.singletonMap("a5", 200L), NO_LINKS)));
        assertNotEquals(key(message), key(InfoFormats.message(text, listed, live, NO_TIMES, NO_LINKS)));
    }

    /** This many links, "Link 0" to https://example.com/0 and so on, read from JSON as the config is. */
    private static List<InfoLink> links(int count) {
        List<InfoLink> links = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            links.add(new Gson().fromJson(
                    "{\"label\":\"Link " + i + "\",\"url\":\"https://example.com/" + i + "\"}", InfoLink.class));
        }
        return links;
    }

    @Test
    void eachLinkBecomesALinkButtonInTheConfigsOrder() {
        List<Button> buttons = InfoFormats.buttons(links(3));
        assertEquals(3, buttons.size());
        for (int i = 0; i < 3; i++) {
            assertEquals("Link " + i, buttons.get(i).getLabel());
            assertEquals("https://example.com/" + i, buttons.get(i).getUrl());
            assertEquals(ButtonStyle.LINK, buttons.get(i).getStyle());
        }
        assertTrue(InfoFormats.buttons(NO_LINKS).isEmpty());
    }

    @Test
    void withNoLinkTheMessageHasNoRowOfButtons() {
        assertTrue(textOnly(Collections.singletonList("Welcome")).getComponents().isEmpty());
    }

    @Test
    void theButtonsStandUnderTheMessageFiveToARow() {
        MessageCreateData message = InfoFormats.message(Collections.singletonList("Welcome"),
                Collections.emptyList(), Collections.emptyList(), NO_TIMES, links(7));
        assertEquals(2, message.getComponents().size());
        List<Button> first = message.getComponents().get(0).asActionRow().getButtons();
        List<Button> second = message.getComponents().get(1).asActionRow().getButtons();
        assertEquals(5, first.size());
        assertEquals(2, second.size());
        assertEquals("Link 0", first.get(0).getLabel());
        assertEquals("Link 5", second.get(0).getLabel());
        assertEquals("https://example.com/6", second.get(1).getUrl());
    }

    @Test
    void theMostLinksTheConfigAllowsFitUnderOneMessage() {
        MessageCreateData message = InfoFormats.message(Collections.singletonList("Welcome"),
                Collections.emptyList(), Collections.emptyList(), NO_TIMES, links(DiscordConfig.MAX_INFO_LINKS));
        assertEquals(5, message.getComponents().size());
    }

    @Test
    void theButtonsArePartOfWhatTellsTwoMessagesApart() {
        List<String> text = Collections.singletonList("Welcome");
        String two = key(InfoFormats.message(text, Collections.emptyList(), Collections.emptyList(), NO_TIMES,
                links(2)));
        assertEquals(two, key(InfoFormats.message(text, Collections.emptyList(), Collections.emptyList(), NO_TIMES,
                links(2))));
        assertNotEquals(two, key(InfoFormats.message(text, Collections.emptyList(), Collections.emptyList(),
                NO_TIMES, links(3))));
        assertNotEquals(two, key(textOnly(text)));
    }

    @Test
    void theMessagePingsNobody() {
        MessageCreateData message = textOnly(Collections.singletonList("@everyone read the rules"));
        assertEquals("@everyone read the rules", message.getContent());
        assertTrue(message.getAllowedMentions().isEmpty());
    }

    @Test
    void onlineShowsEveryServerInAnEmbedWithItsId() {
        MessageEmbed online = InfoFormats.online(Arrays.asList(entry("a5", ServerState.STARTED, "Steve", "_Alex_"),
                entry("sb", ServerState.OFFLINE)));

        assertEquals("Servers" + InfoFormats.SEP + "2 players online", online.getTitle());
        assertEquals("`[A5]` **Name of a5**\n"
                + InfoFormats.GREEN + " online" + InfoFormats.SEP + "2/40 players" + InfoFormats.SEP
                + "`a5.example.com`\n"
                + "Steve, \\_Alex\\_\n"
                + "\n"
                + "`[SB]` **Name of sb**\n"
                + InfoFormats.RED + " offline" + InfoFormats.SEP + "`sb.example.com`", online.getDescription());
    }

    @Test
    void onlineWithNoServerSaysSo() {
        MessageEmbed online = InfoFormats.online(Collections.emptyList());
        assertEquals("Servers", online.getTitle());
        assertEquals("No game server has connected yet.", online.getDescription());
    }

    @Test
    void onlinePutsRunningServersFirstAndKeepsTheHubsOrderOtherwise() {
        String text = InfoFormats.online(Arrays.asList(entry("a", ServerState.OFFLINE),
                entry("b", ServerState.STARTED), entry("c", ServerState.CRASHED),
                entry("d", ServerState.UNRESPONSIVE))).getDescription();

        assertTrue(text.indexOf("`[B]`") < text.indexOf("`[D]`"));
        assertTrue(text.indexOf("`[D]`") < text.indexOf("`[A]`"));
        assertTrue(text.indexOf("`[A]`") < text.indexOf("`[C]`"));
    }

    @Test
    void onlineCountsThePlayersOfRunningServersOnly() {
        assertEquals("Servers" + InfoFormats.SEP + "3 players online",
                InfoFormats.online(Arrays.asList(entry("a", ServerState.STARTED, "Steve", "Alex"),
                        entry("b", ServerState.STARTED, "Sam"), entry("c", ServerState.OFFLINE, "Gone"))).getTitle());
        assertEquals("Servers" + InfoFormats.SEP + "1 player online",
                InfoFormats.online(Collections.singletonList(entry("a", ServerState.STARTED, "Steve"))).getTitle());
    }

    @Test
    void onlinesColourSumsUpTheServers() {
        assertEquals(Colours.GREEN, colour(ServerState.STARTED, ServerState.STARTED));
        assertEquals(Colours.ORANGE, colour(ServerState.STARTED, ServerState.OFFLINE));
        assertEquals(Colours.ORANGE, colour(ServerState.STARTED, ServerState.UNRESPONSIVE));
        assertEquals(Colours.ORANGE, colour(ServerState.STARTING));
        assertEquals(Colours.RED, colour(ServerState.STOPPED, ServerState.CRASHED));
    }

    @Test
    void theInfoMessagesColourComesFromTheListedServersOnly() {
        List<InfoServer> a5 = Collections.singletonList(listed(A5));
        S2CServerEntry up = entry("a5", ServerState.STARTED);
        assertEquals(Colours.GREEN, infoColour(a5, Collections.singletonList(up)));
        // Not in info_servers, so it doesn't count
        assertEquals(Colours.GREEN, infoColour(a5, Arrays.asList(up, entry("sb", ServerState.OFFLINE))));
        // Listed, but the hub hasn't heard from it
        assertEquals(Colours.RED, infoColour(a5, Collections.emptyList()));
        assertEquals(Colours.ORANGE,
                infoColour(Arrays.asList(listed(A5), new InfoServer("sb")), Collections.singletonList(up)));
    }

    /** The colour of the info message's embed. */
    private static int infoColour(List<InfoServer> listed, List<S2CServerEntry> live) {
        return InfoFormats.message(Collections.emptyList(), listed, live, NO_TIMES, NO_LINKS).getEmbeds().get(0)
                .getColorRaw();
    }

    /** The colour of the answer to /online for servers in these states. */
    private static int colour(ServerState... states) {
        List<S2CServerEntry> servers = new ArrayList<>();
        for (ServerState state : states) {
            servers.add(entry("s" + servers.size(), state));
        }
        return InfoFormats.online(servers).getColorRaw();
    }

    @Test
    void onlineNeverPassesDiscordsLimit() {
        List<S2CServerEntry> servers = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            servers.add(entry("s" + i, ServerState.STARTED, "Steve"));
        }

        String text = InfoFormats.online(servers).getDescription();

        assertEquals(InfoFormats.MAX_LIST, text.length());
        assertTrue(text.endsWith("…"));
    }
}
