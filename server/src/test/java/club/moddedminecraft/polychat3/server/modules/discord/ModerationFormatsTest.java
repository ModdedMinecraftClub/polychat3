package club.moddedminecraft.polychat3.server.modules.discord;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.server.hub.Ban;
import club.moddedminecraft.polychat3.server.hub.Warn;

/** The exact lines the bot answers /ban, /unban, /bans, /warn and /warnings with. */
class ModerationFormatsTest {

    @Test
    void aBanSaysWhoWhyAndHowManyServersWereTold() {
        assertEquals("Banned Steve: griefing spawn\nTold 2 game servers. One that isn't running is told when it starts.",
                ModerationFormats.banDone("Steve", "griefing spawn", null, true, 2));
        assertEquals("Banned Steve: griefing spawn\nTold 1 game server. One that isn't running is told when it starts.",
                ModerationFormats.banDone("Steve", "griefing spawn", null, true, 1));
    }

    @Test
    void aBanWithNoServerRunningSaysEachIsToldLater() {
        assertEquals("Banned Steve: griefing spawn\nNo game server is running. Each one is told when it starts.",
                ModerationFormats.banDone("Steve", "griefing spawn", null, true, 0));
    }

    @Test
    void aBanThatChangedNothingSaysSo() {
        assertEquals("Steve is already banned.", ModerationFormats.banDone("Steve", "griefing spawn", null, false, 0));
    }

    @Test
    void aBanWithAnEndSaysWhen() {
        assertEquals("Banned Steve until <t:1700000000:f>: griefing\nTold 1 game server. One that isn't running is told"
                + " when it starts.", ModerationFormats.banDone("Steve", "griefing", 1700000000L, true, 1));
        assertEquals("Steve is already banned until <t:1700000000:f>.",
                ModerationFormats.banDone("Steve", "griefing", 1700000000L, false, 0));
        assertEquals(Collections.singletonList("1 player is banned:\nSteve: griefing (<t:5:d>, by <@42>, until <t:9:f>)"),
                ModerationFormats.banList(Collections.singletonList(
                        new Ban("Steve", null, "griefing", "42", 5L, false, 9L))));
    }

    @Test
    void anUnbanSaysWhoAndHowManyServersWereTold() {
        assertEquals("Unbanned Steve.\nTold 3 game servers. One that isn't running is told when it starts.",
                ModerationFormats.unbanDone("Steve", true, 3));
        assertEquals("Unbanned Steve.\nNo game server is running. Each one is told when it starts.",
                ModerationFormats.unbanDone("Steve", true, 0));
    }

    @Test
    void anUnbanThatChangedNothingSaysSo() {
        assertEquals("Steve is not banned.", ModerationFormats.unbanDone("Steve", false, 0));
    }

    /** A name may hold underscores and a reason anything but @, and neither may turn into Discord formatting. */
    @Test
    void theNameAndTheReasonAreEscaped() {
        assertEquals("Banned \\_Steve\\_: \\*\\*griefing\\*\\*\nTold 1 game server. One that isn't running is told when"
                + " it starts.", ModerationFormats.banDone("_Steve_", "**griefing**", null, true, 1));
        assertEquals("\\_Steve\\_ is already banned.", ModerationFormats.banDone("_Steve_", "x", null, false, 0));
        assertEquals("Unbanned \\_Steve\\_.\nTold 1 game server. One that isn't running is told when it starts.",
                ModerationFormats.unbanDone("_Steve_", true, 1));
        assertEquals("\\_Steve\\_ is not banned.", ModerationFormats.unbanDone("_Steve_", false, 0));
    }

    /** What was typed can be thousands of characters, so the refusals never repeat it. */
    @Test
    void theRefusalsSayTheRuleAndRepeatNothing() {
        assertEquals("That is not a Minecraft name: 1 to 16 letters, digits and `_`.", ModerationFormats.notAName());
        assertEquals("That reason can't be used: it must be 1 to 200 characters and hold no `@`.",
                ModerationFormats.notAReason());
        assertFalse(ModerationFormats.notAReason().contains("@a"));
    }

    @Test
    void anEmptyBanListSaysNobodyIsBanned() {
        assertEquals(Collections.singletonList("Nobody is banned."),
                ModerationFormats.banList(Collections.emptyList()));
    }

    @Test
    void aBanListSaysWhoWhyWhenAndWhereFrom() {
        List<Ban> bans = Arrays.asList(
                new Ban("Alex", null, "spam", "console", 1700000100L, false),
                new Ban("Bob", null, "xray", "069a79f4-44e9-4726-a5be-fca90e38aaf5", 1700000200L, false),
                new Ban("Steve", null, "griefing spawn", "42", 1700000000L, false));
        assertEquals(Collections.singletonList("3 players are banned:\n"
                + "Alex: spam (<t:1700000100:d>, from a console)\n"
                + "Bob: xray (<t:1700000200:d>, in game)\n"
                + "Steve: griefing spawn (<t:1700000000:d>, by <@42>)"), ModerationFormats.banList(bans));
    }

    @Test
    void aBanListOfOneSaysOnePlayer() {
        assertEquals(Collections.singletonList("1 player is banned:\nSteve: griefing (<t:5:d>, by <@42>)"),
                ModerationFormats.banList(Collections.singletonList(ban("Steve", "griefing", false))));
    }

    /** An unban keeps the entry and marks it pardoned; the list shows only who is banned now. */
    @Test
    void aBanListLeavesOutThePardoned() {
        assertEquals(Collections.singletonList("1 player is banned:\nSteve: griefing (<t:5:d>, by <@42>)"),
                ModerationFormats.banList(Arrays.asList(ban("Alex", "spam", true), ban("Steve", "griefing", false))));
        assertEquals(Collections.singletonList("Nobody is banned."),
                ModerationFormats.banList(Collections.singletonList(ban("Alex", "spam", true))));
    }

    @Test
    void aBanListEscapesTheNameAndTheReason() {
        assertEquals(Collections.singletonList("1 player is banned:\n\\_Steve\\_: \\*\\*x\\*\\* (<t:5:d>, by <@42>)"),
                ModerationFormats.banList(Collections.singletonList(ban("_Steve_", "**x**", false))));
    }

    /** A game server sends "by" in its ban frame, so only digits alone may become a mention. */
    @Test
    void aBanListNeverRepeatsWhoBannedUnlessItIsADiscordId() {
        for (String by : new String[] {"everyone", "42> @everyone", "&42", "123456789012345678901", "", null}) {
            String list = ModerationFormats.banList(
                    Collections.singletonList(new Ban("Steve", null, "x", by, 5L, false))).get(0);
            assertEquals("1 player is banned:\nSteve: x (<t:5:d>, in game)", list, "by " + by);
        }
    }

    @Test
    void aLongBanListCarriesOnInTheNextMessageAndNeverCutsALine() {
        String reason = String.join("", Collections.nCopies(200, "r"));
        List<Ban> bans = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            bans.add(ban("Player" + i, reason, false));
        }
        List<String> messages = ModerationFormats.banList(bans);
        assertEquals(3, messages.size());
        List<String> lines = new ArrayList<>();
        for (String message : messages) {
            assertTrue(message.length() <= DiscordFormats.MESSAGE_LIMIT, "length " + message.length());
            lines.addAll(Arrays.asList(message.split("\n")));
        }
        assertEquals("20 players are banned:", lines.get(0));
        assertEquals(21, lines.size());
        for (int i = 0; i < 20; i++) {
            assertEquals("Player" + i + ": " + reason + " (<t:5:d>, by <@42>)", lines.get(i + 1));
        }
    }

    @Test
    void aBanListPastTheMessageCapSaysHowManyAreLeftOut() {
        String reason = String.join("", Collections.nCopies(200, "r"));
        List<Ban> bans = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            bans.add(ban("Player" + i, reason, false));
        }
        List<String> messages = ModerationFormats.banList(bans);
        assertEquals(DiscordFormats.MAX_MESSAGES, messages.size());
        int shown = 0;
        for (String message : messages) {
            assertTrue(message.length() <= DiscordFormats.MESSAGE_LIMIT, "length " + message.length());
            for (String line : message.split("\n")) {
                if (line.startsWith("Player")) {
                    shown++;
                }
            }
        }
        assertTrue(messages.get(0).startsWith("100 players are banned:\n"));
        assertTrue(shown > 0 && shown < 100, "shown " + shown);
        assertTrue(messages.get(messages.size() - 1).endsWith("\n… and " + (100 - shown) + " more."));
    }

    @Test
    void aWarnSaysWhoWhyAndWhenThePlayerIsTold() {
        assertEquals("Warned Steve: spamming chat\n`[A5]` was asked to tell them now.",
                ModerationFormats.warnDone("Steve", "spamming chat", "a5"));
        assertEquals("Warned Steve: spamming chat\nThey are on no game server now. They are told when they next join"
                + " one.", ModerationFormats.warnDone("Steve", "spamming chat", null));
        assertEquals("Warned \\_Steve\\_: \\*\\*x\\*\\*\n`[A5]` was asked to tell them now.",
                ModerationFormats.warnDone("_Steve_", "**x**", "a5"));
    }

    @Test
    void aPlayerWithNoWarnsGetsOneLine() {
        assertEquals(Collections.singletonList("\\_Steve\\_ has no warns."),
                ModerationFormats.warningList("_Steve_", Collections.emptyList()));
    }

    @Test
    void aWarningListSaysWhenWhyWhereFromAndWhatIsNotToldYet() {
        List<Warn> warns = Arrays.asList(
                new Warn("Steve", null, "spamming chat", "42", 1700000000L, true),
                new Warn("Steve", null, "**again**", "console", 1700000100L, true),
                new Warn("Steve", null, "griefing", "069a79f4-44e9-4726-a5be-fca90e38aaf5", 1700000200L, false));
        assertEquals(Collections.singletonList("Steve has 3 warns:\n"
                + "<t:1700000000:d>: spamming chat (by <@42>)\n"
                + "<t:1700000100:d>: \\*\\*again\\*\\* (from a console)\n"
                + "<t:1700000200:d>: griefing (in game, not told yet)"), ModerationFormats.warningList("Steve", warns));
        assertEquals(Collections.singletonList("Steve has 1 warn:\n<t:1700000000:d>: spamming chat (by <@42>)"),
                ModerationFormats.warningList("Steve", warns.subList(0, 1)));
    }

    @Test
    void aLongWarningListIsSplitAndCappedAsTheBanListIs() {
        String reason = String.join("", Collections.nCopies(200, "r"));
        List<Warn> warns = new ArrayList<>();
        for (int i = 0; i < 100; i++) {
            warns.add(new Warn("Steve", null, reason, "42", 5L, true));
        }
        List<String> messages = ModerationFormats.warningList("Steve", warns);
        assertEquals(DiscordFormats.MAX_MESSAGES, messages.size());
        int shown = 0;
        for (String message : messages) {
            assertTrue(message.length() <= DiscordFormats.MESSAGE_LIMIT, "length " + message.length());
            for (String line : message.split("\n")) {
                if (line.startsWith("<t:5:d>: ")) {
                    shown++;
                }
            }
        }
        assertTrue(messages.get(0).startsWith("Steve has 100 warns:\n"));
        assertTrue(shown > 0 && shown < 100, "shown " + shown);
        assertTrue(messages.get(messages.size() - 1).endsWith("\n… and " + (100 - shown) + " more."));
    }

    /** A ban made from Discord by user 42, at second 5. */
    private static Ban ban(String name, String reason, boolean pardoned) {
        return new Ban(name, null, reason, "42", 5L, pardoned);
    }
}
