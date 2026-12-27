package club.moddedminecraft.polychat3.server.hub;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;

/** What a ban or an unban did: whether the ban list changed, and the game servers that were told to enforce it. */
public final class BanResult {
    private final boolean changed;
    private final Long expires;
    private final Map<String, CompletableFuture<C2SCommandResult>> answers;

    BanResult(boolean changed, Long expires, Map<String, CompletableFuture<C2SCommandResult>> answers) {
        this.changed = changed;
        this.expires = expires;
        this.answers = answers;
    }

    /** @return true if the ban list changed; false if the player already was banned, or wasn't banned. */
    public boolean isChanged() {
        return changed;
    }

    /**
     * @return when the player's ban ends by itself, in seconds since the start of 1970: the new ban's end, or that of
     *         the ban they already had. Null when it never ends and after an unban.
     */
    public Long getExpires() {
        return expires;
    }

    /**
     * The game servers that were running and so were sent the command, by server id and sorted. Each future is
     * completed on the hub thread with that server's commandResult, or exceptionally with CommandFailed when it
     * gives none. A game answers "not ok" for a name it doesn't know, so the output is worth showing. Empty when
     * the list didn't change or no server is running; a server that isn't running gets the whole list when it
     * next starts.
     */
    public Map<String, CompletableFuture<C2SCommandResult>> getAnswers() {
        return answers;
    }
}
