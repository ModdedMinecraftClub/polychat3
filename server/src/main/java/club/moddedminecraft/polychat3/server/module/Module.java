package club.moddedminecraft.polychat3.server.module;

import java.util.Collections;
import java.util.List;

/**
 * A part of the hub that config switches on by name, such as broadcasts. The hub enables the modules named in
 * "modules", in that order, before it accepts connections, and disables them in reverse when it stops.
 */
public interface Module {

    /** The name config's "modules" list uses, for example "broadcasts". */
    String id();

    /** Starts the module. An exception stops the hub from starting. */
    void enable(ModuleContext context) throws Exception;

    /** Stops the module: cancels its timers and stops its threads. Nothing by default. */
    default void disable() {
    }

    /**
     * Reads the module's config file again and uses it from now on. The module checks the whole file before it
     * changes anything, so a file with a mistake leaves the settings in use as they were. Called on the hub
     * thread. Nothing by default, for a module without a config file.
     *
     * @return the names of the settings that changed but are only read when the hub starts, so they wait for a
     *         restart of the hub; empty when everything in the file is in use.
     * @throws Exception if the file can't be read or a setting is invalid; the old settings stay in use.
     */
    default List<String> reload() throws Exception {
        return Collections.emptyList();
    }
}
