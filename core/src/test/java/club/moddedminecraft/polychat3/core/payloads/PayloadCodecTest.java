package club.moddedminecraft.polychat3.core.payloads;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerList;

class PayloadCodecTest {
    /** Every example frame in PROTOCOL.md decodes, and encodes back to the same text. */
    @Test
    void protocolExamplesRoundTrip() throws IOException, ProtocolException {
        List<String> lines = Files.readAllLines(Paths.get("../PROTOCOL.md"), StandardCharsets.UTF_8);
        int examples = 0;
        for (String line : lines) {
            PayloadCodec codec = line.startsWith("> {") ? PayloadCodec.C2S
                    : line.startsWith("< {") ? PayloadCodec.S2C : null;
            if (codec == null) {
                continue;
            }
            String frame = line.substring(2);
            assertEquals(frame, PayloadCodec.encode(codec.decode(frame)));
            examples++;
        }
        assertFalse(examples == 0, "no example frames found in PROTOCOL.md");
    }

    @Test
    void rejectsFramesThatBreakTheProtocol() {
        String[] frames = {
                "{type:'heartbeat'}",
                "{\"type\":\"heartbeat\"} x",
                "[1]",
                "{\"type\":\"pong\"}",
                "{\"type\":\"commandResult\",\"id\":\"x\",\"ok\":\"yes\",\"output\":\"o\",\"truncated\":false,\"seq\":4}",
                "{\"type\":\"commandResult\",\"id\":\"x\",\"ok\":true,\"output\":\"o\",\"truncated\":false,\"seq\":\"4\"}",
                "{\"type\":\"chatMessage\",\"player\":5,\"senderId\":\"u\",\"message\":\"m\",\"seq\":1}",
                "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":null,\"message\":\"m\",\"seq\":1}",
                "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":\"u\",\"message\":\"m\",\"seq\":1,\"x\":1}",
                "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":\"u\",\"message\":\"m\"}",
                "{\"type\":\"playerJoin\",\"player\":\"p\",\"uuid\":\"u\",\"online\":3000000000,\"seq\":1}",
                "{\"type\":\"serverStatus\",\"state\":\"bogus\",\"seq\":3}",
                "{\"type\":\"playerList\",\"players\":[null],\"seq\":1}",
                "{\"type\":\"playerList\",\"players\":[{\"name\":\"a\",\"uuid\":\"u\",\"x\":1}],\"seq\":1}",
                "{\"type\":\"playerList\",\"players\":[{\"name\":\"a\"}],\"seq\":1}",
                "{\"type\":\"serverInfo\",\"loader\":\"forge\",\"seq\":1}",
                "{\"type\":\"serverInfo\",\"loader\":\"forge\",\"minecraft\":1.12,\"seq\":1}",
        };
        for (String frame : frames) {
            assertThrows(ProtocolException.class, () -> PayloadCodec.C2S.decode(frame), frame);
        }
    }

    @Test
    void rejectsAnIntegerNotWrittenAsOne() {
        String[] numbers = { "1.0", "1e0", "1E0", "10e-1", "-0" };
        for (String number : numbers) {
            String frame = "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":\"u\",\"message\":\"m\",\"seq\":"
                    + number + "}";
            assertThrows(ProtocolException.class, () -> PayloadCodec.C2S.decode(frame), frame);
        }
    }

    @Test
    void rejectsANumberTooBigToReadWhereverItIs() {
        // Gson throws NumberFormatException when asked for these as a long, which must not escape decode
        String[] numbers = { "1e10000", "1e99999999999", "1e-99999999999", "-1e999999999" };
        for (String number : numbers) {
            String[] frames = {
                    "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":\"u\",\"message\":\"m\",\"seq\":" + number + "}",
                    "{\"type\":\"chatMessage\",\"player\":" + number + ",\"senderId\":\"u\",\"message\":\"m\",\"seq\":1}",
                    "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":\"u\",\"message\":\"m\",\"seq\":1,\"x\":"
                            + number + "}",
                    "{\"type\":\"playerList\",\"players\":[{\"name\":\"a\",\"uuid\":\"u\",\"x\":[" + number + "]}],\"seq\":1}",
            };
            for (String frame : frames) {
                assertThrows(ProtocolException.class, () -> PayloadCodec.C2S.decode(frame), frame);
            }
        }
    }

    @Test
    void rejectsAFrameNestedTooDeepWithoutOverflowingTheStack() {
        StringBuilder frame = new StringBuilder("{\"type\":\"heartbeat\",\"x\":");
        for (int i = 0; i < 20_000; i++) {
            frame.append('[');
        }
        for (int i = 0; i < 20_000; i++) {
            frame.append(']');
        }
        frame.append('}');
        assertThrows(ProtocolException.class, () -> PayloadCodec.C2S.decode(frame.toString()));
    }

    @Test
    void handshakeVersionIsNullForAVersionNotWrittenAsAnInteger() {
        String[] versions = { "2.0", "1.5", "2e0", "-0", "1e10000", "1e99999999999" };
        for (String version : versions) {
            assertNull(PayloadCodec.handshakeVersion("{\"type\":\"handshake\",\"version\":" + version + "}"), version);
        }
    }

    @Test
    void handshakeVersionReadsTheVersionWhateverElseTheFrameHolds() {
        String current = "{\"type\":\"handshake\",\"version\":1,\"server\":\"a5\",\"name\":\"A\",\"token\":\"t\","
                + "\"session\":1,\"state\":\"started\",\"colour\":\"gold\",\"address\":\"\",\"maxPlayers\":20,"
                + "\"hubSession\":0,\"lastRelayed\":0}";
        assertEquals(Integer.valueOf(1), PayloadCodec.handshakeVersion(current));
        // A later version's handshake, which decode refuses: other fields, and version not first
        assertEquals(Integer.valueOf(2),
                PayloadCodec.handshakeVersion("{\"type\":\"handshake\",\"version\":2,\"somethingNew\":[true]}"));
        assertEquals(Integer.valueOf(7), PayloadCodec.handshakeVersion("{\"version\":7,\"type\":\"handshake\"}"));
    }

    @Test
    void handshakeVersionIsNullUnlessTheFrameIsAHandshakeWithANumberAsItsVersion() {
        String[] frames = {
                "",
                "not json",
                "[1]",
                "{}",
                "{\"version\":2}",
                "{\"type\":null,\"version\":2}",
                "{\"type\":[\"handshake\"],\"version\":2}",
                "{\"type\":\"chatMessage\",\"version\":2}",
                "{\"type\":\"handshake\"}",
                "{\"type\":\"handshake\",\"version\":null}",
                "{\"type\":\"handshake\",\"version\":\"2\"}",
                "{\"type\":\"handshake\",\"version\":true}",
                "{\"type\":\"handshake\",\"version\":[2]}",
                "{\"type\":\"handshake\",\"version\":{\"number\":2}}",
        };
        for (String frame : frames) {
            assertNull(PayloadCodec.handshakeVersion(frame), frame);
        }
    }

    @Test
    void rejectsNestedFieldMissingInHubFrame() {
        String frame = "{\"type\":\"handshakeAccepted\",\"version\":1,\"session\":1,\"lastSeq\":0,\"servers\":[{\"id\":\"g\","
                + "\"name\":\"G\",\"colour\":\"gold\",\"address\":\"a\",\"state\":\"started\",\"players\":[]}]}";
        assertThrows(ProtocolException.class, () -> PayloadCodec.S2C.decode(frame));
    }

    @Test
    void errorMessagesQuoteOnlyTheStartOfABigFrame() {
        // The message goes back in a protocolError, which must stay far below MAX_FRAME_BYTES
        char[] filler = new char[100_000];
        Arrays.fill(filler, 'x');
        String big = new String(filler);
        String[] frames = {
                "{" + big,
                "[\"" + big + "\"]",
                "{\"type\":\"" + big + "\"}",
                "{\"type\":\"chatMessage\",\"player\":\"p\",\"senderId\":\"u\",\"message\":\"" + big + "\",\"seq\":1,\"x\":1}",
        };
        for (String frame : frames) {
            ProtocolException e = assertThrows(ProtocolException.class, () -> PayloadCodec.C2S.decode(frame));
            assertTrue(e.getMessage().length() < 1000, "message is " + e.getMessage().length() + " chars");
        }
    }

    @Test
    void encodeRejectsNullFields() {
        assertThrows(IllegalArgumentException.class, () -> PayloadCodec.encode(new ProtocolError(null, "m")));
        assertThrows(IllegalArgumentException.class, () -> PayloadCodec.encode(
                new C2SPlayerList(1, Collections.singletonList(new PlayerInfo("a", null)))));
    }
}
