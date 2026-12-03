package club.moddedminecraft.polychat3.server.module;

import java.util.Collections;
import java.util.List;

/** How one module's reload went: it uses its new config, or it kept the old one and says why. */
public final class ReloadResult {
    private final String module;
    private final boolean ok;
    private final List<String> needRestart;
    private final String reason;

    private ReloadResult(String module, boolean ok, List<String> needRestart, String reason) {
        this.module = module;
        this.ok = ok;
        this.needRestart = needRestart;
        this.reason = reason;
    }

    /**
     * The result for a module that uses its new config.
     *
     * @param module the module's id.
     * @param needRestart the settings that changed but wait for a restart of the hub, as the module's reload gave
     *        them.
     */
    public static ReloadResult ok(String module, List<String> needRestart) {
        return new ReloadResult(module, true, needRestart, null);
    }

    /**
     * The result for a module whose reload threw, so it kept its old config.
     *
     * @param module the module's id.
     * @param reason the exception's message; may be null, since not every exception has one.
     */
    public static ReloadResult failed(String module, String reason) {
        return new ReloadResult(module, false, Collections.emptyList(), reason);
    }

    /** The module's id, for example "restarts". */
    public String getModule() {
        return module;
    }

    /** @return true if the module uses its new config, false if it kept the old one. */
    public boolean isOk() {
        return ok;
    }

    /** The settings that changed but wait for a restart of the hub. Empty for a reload that failed. */
    public List<String> getNeedRestart() {
        return needRestart;
    }

    /** Why the reload failed. Null for one that worked, and for a failure whose exception had no message. */
    public String getReason() {
        return reason;
    }
}
