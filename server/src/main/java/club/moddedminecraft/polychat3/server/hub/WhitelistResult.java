package club.moddedminecraft.polychat3.server.hub;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;

/** What a change to the whitelist did: the players it changed, and the game servers that were told. */
public final class WhitelistResult {
    private final List<String> changed;
    private final Map<String, List<CompletableFuture<C2SCommandResult>>> answers;

    WhitelistResult(List<String> changed, Map<String, List<CompletableFuture<C2SCommandResult>>> answers) {
        this.changed = changed;
        this.answers = answers;
    }

    /** @return the names that were added or removed; the others already were that way. */
    public List<String> getChanged() {
        return changed;
    }

    /**
     * The game servers that were running and so were sent the commands, by server id and sorted. Each has one future
     * for each changed name, in the same order, completed on the hub thread with that server's commandResult, or
     * exceptionally with CommandFailed when it gives none. Empty when nothing changed or no server is running; a
     * server that isn't running gets the whole list when it next starts.
     */
    public Map<String, List<CompletableFuture<C2SCommandResult>>> getAnswers() {
        return answers;
    }
}
