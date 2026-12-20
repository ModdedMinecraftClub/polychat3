package club.moddedminecraft.polychat3.core.payloads;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SBan;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SChatMessage;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SHandshake;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SHeartbeat;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SMute;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerJoin;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerLeave;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SPlayerList;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SServerInfo;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SServerStatus;
import club.moddedminecraft.polychat3.core.payloads.c2s.C2SWarn;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CAcknowledgement;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CChatMessage;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CHandshakeAccepted;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CMute;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CMuteList;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerJoin;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerLeave;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerList;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerStatus;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CSystemMessage;

/**
 * Turns payloads into JSON frames and back, so neither the client nor the hub handles JSON itself.
 *
 * <p>Each instance decodes one direction: the hub uses {@link #C2S}, the client uses {@link #S2C}.
 * {@link #encode(Payload)} works for any payload.
 */
public final class PayloadCodec {
    /** How much of a frame an error message quotes, so the protocolError it goes into stays far below MAX_FRAME_BYTES. */
    private static final int QUOTED_CHARS = 200;
    /** An integer as {@link #encode(Payload)} writes one: digits only, no leading zero, and - in front if negative. */
    private static final Pattern INTEGER = Pattern.compile("0|-?[1-9][0-9]*");
    private static final Gson GSON = new GsonBuilder()
            .disableHtmlEscaping() // keeps < and = one byte each
            .serializeNulls() // so a null field shows up, and is refused, instead of vanishing
            .setStrictness(Strictness.STRICT) // Gson's default reader accepts non-JSON like {type:'x'}
            .create();

    /** Decodes what a client sends. Used by the hub. */
    public static final PayloadCodec C2S = new PayloadCodec()
            .register(C2SHandshake.TYPE, C2SHandshake.class)
            .register(C2SHeartbeat.TYPE, C2SHeartbeat.class)
            .register(C2SChatMessage.TYPE, C2SChatMessage.class)
            .register(C2SPlayerJoin.TYPE, C2SPlayerJoin.class)
            .register(C2SPlayerLeave.TYPE, C2SPlayerLeave.class)
            .register(C2SPlayerList.TYPE, C2SPlayerList.class)
            .register(C2SServerStatus.TYPE, C2SServerStatus.class)
            .register(C2SCommandResult.TYPE, C2SCommandResult.class)
            .register(C2SBan.TYPE, C2SBan.class)
            .register(C2SMute.TYPE, C2SMute.class)
            .register(C2SWarn.TYPE, C2SWarn.class)
            .register(C2SServerInfo.TYPE, C2SServerInfo.class)
            .register(ProtocolError.TYPE, ProtocolError.class);

    /** Decodes what the hub sends. Used by the client. */
    public static final PayloadCodec S2C = new PayloadCodec()
            .register(S2CHandshakeAccepted.TYPE, S2CHandshakeAccepted.class)
            .register(S2CAcknowledgement.TYPE, S2CAcknowledgement.class)
            .register(S2CChatMessage.TYPE, S2CChatMessage.class)
            .register(S2CPlayerJoin.TYPE, S2CPlayerJoin.class)
            .register(S2CPlayerLeave.TYPE, S2CPlayerLeave.class)
            .register(S2CPlayerList.TYPE, S2CPlayerList.class)
            .register(S2CServerStatus.TYPE, S2CServerStatus.class)
            .register(S2CRunCommand.TYPE, S2CRunCommand.class)
            .register(S2CSystemMessage.TYPE, S2CSystemMessage.class)
            .register(S2CMuteList.TYPE, S2CMuteList.class)
            .register(S2CMute.TYPE, S2CMute.class)
            .register(ProtocolError.TYPE, ProtocolError.class);

    private final Map<String, Class<? extends Payload>> types = new HashMap<>();

    private PayloadCodec() {
    }

    private PayloadCodec register(String type, Class<? extends Payload> payloadClass) {
        types.put(type, payloadClass);
        return this;
    }

    /**
     * Encodes a payload as a JSON frame, with {@code type} first.
     *
     * @param payload the payload to send
     * @return the frame, ready to send
     * @throws IllegalArgumentException if any field is null, which would break the protocol
     */
    public static String encode(Payload payload) {
        JsonObject frame = toFrame(payload);
        if (hasNull(frame)) {
            throw new IllegalArgumentException("null field in " + GSON.toJson(frame));
        }
        return GSON.toJson(frame);
    }

    /**
     * Decodes a frame sent in this codec's direction.
     *
     * @param frame the frame as received
     * @return the payload; check its class to handle it
     * @throws ProtocolException if the frame breaks the protocol
     */
    public Payload decode(String frame) throws ProtocolException {
        JsonObject json = parse(frame);
        Class<? extends Payload> type = typeOf(json);

        Payload payload;
        try {
            payload = GSON.fromJson(json, type);
        } catch (JsonParseException e) {
            throw new ProtocolException("bad frame: " + quote(frame), e);
        }

        // Gson is lenient: it ignores unknown fields, defaults missing ones and converts between types.
        // A frame that follows the protocol encodes back to the same JSON values as we received.
        // The comparison takes 1.0 and 1 for the same value, so the numbers' own text is checked as well.
        JsonObject expected = toFrame(payload);
        if (hasNull(expected) || hasNonInteger(json) || !expected.equals(json)) {
            throw new ProtocolException("frame doesn't match its type: got " + quote(frame)
                    + ", expected " + quote(GSON.toJson(expected)));
        }
        return payload;
    }

    /**
     * The protocol version a handshake frame claims, read without checking anything else in the frame. A client on
     * another version may send a handshake with other fields, which {@link #decode(String)} refuses before anyone
     * can compare versions.
     *
     * @param frame the first frame of a connection, as received
     * @return the version, or null when the frame is not a JSON object of type handshake with an integer as its
     *         version
     */
    public static Integer handshakeVersion(String frame) {
        JsonObject json;
        try {
            json = parse(frame);
        } catch (ProtocolException e) {
            // Not a JSON object. The message quotes the frame, which may hold the token, so it goes no further
            return null;
        }
        JsonElement type = json.get("type");
        JsonElement version = json.get("version");
        if (type == null || !type.isJsonPrimitive() || !type.getAsString().equals(C2SHandshake.TYPE)) {
            return null;
        }
        if (version == null || !version.isJsonPrimitive() || !version.getAsJsonPrimitive().isNumber()) {
            return null;
        }
        // Reading 1e99999999999 as an int throws, and 2.0 is no version either
        if (hasNonInteger(version)) {
            return null;
        }
        return version.getAsInt();
    }

    private static JsonObject parse(String frame) throws ProtocolException {
        JsonElement json;
        try {
            json = GSON.fromJson(frame, JsonElement.class); // also refuses data after the value
        } catch (JsonParseException e) {
            throw new ProtocolException("not JSON: " + quote(frame), e);
        }
        if (!(json instanceof JsonObject)) { // null for an empty frame
            throw new ProtocolException("not a JSON object: " + quote(frame));
        }
        return (JsonObject) json;
    }

    private Class<? extends Payload> typeOf(JsonObject json) throws ProtocolException {
        JsonElement type = json.get("type");
        Class<? extends Payload> payloadClass = null;
        if (type != null && type.isJsonPrimitive()) {
            payloadClass = types.get(type.getAsString());
        }
        if (payloadClass == null) {
            throw new ProtocolException("missing or unknown type: " + quote(String.valueOf(type)));
        }
        return payloadClass;
    }

    private static JsonObject toFrame(Payload payload) {
        JsonObject frame = new JsonObject();
        frame.addProperty("type", payload.type());
        for (Map.Entry<String, JsonElement> field : GSON.toJsonTree(payload).getAsJsonObject().entrySet()) {
            frame.add(field.getKey(), field.getValue());
        }
        return frame;
    }

    private static boolean hasNull(JsonElement element) {
        if (element.isJsonObject()) {
            return element.getAsJsonObject().asMap().values().stream().anyMatch(PayloadCodec::hasNull);
        }
        if (element.isJsonArray()) {
            return element.getAsJsonArray().asList().stream().anyMatch(PayloadCodec::hasNull);
        }
        return element.isJsonNull();
    }

    /**
     * @return true if any number in element, at any depth, is not written as {@link #INTEGER}. 1.0, 1e0 and -0 each
     *         mean a whole number, but the protocol only has integers.
     */
    private static boolean hasNonInteger(JsonElement element) {
        if (element.isJsonObject()) {
            return element.getAsJsonObject().asMap().values().stream().anyMatch(PayloadCodec::hasNonInteger);
        }
        if (element.isJsonArray()) {
            return element.getAsJsonArray().asList().stream().anyMatch(PayloadCodec::hasNonInteger);
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            return false;
        }
        // The text is never turned into a number: Gson throws for one like 1e99999999999
        return !INTEGER.matcher(element.getAsString()).matches();
    }

    /** @return string as it is if short, else its first {@link #QUOTED_CHARS} chars and "...". For error messages. */
    private static String quote(String string) {
        if (string.length() <= QUOTED_CHARS) {
            return string;
        }
        return string.substring(0, QUOTED_CHARS) + "...";
    }
}
