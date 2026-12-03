package club.moddedminecraft.polychat3.server.modules.console;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.payloads.c2s.C2SCommandResult;
import club.moddedminecraft.polychat3.server.module.Module;
import club.moddedminecraft.polychat3.server.module.ModuleContext;
import club.moddedminecraft.polychat3.server.module.ReloadResult;

/**
 * Reads commands typed into the hub's console, one per line. {@code run <server> <name> [args...]} runs a command
 * on a game server, and {@code reload} has every module read its config file again.
 */
public class ConsoleModule implements Module {
    private ModuleContext context;
    private static final Logger LOG = LoggerFactory.getLogger(ConsoleModule.class);

    @Override
    public String id() {
        return "console";
    }

    @Override
    public void enable(ModuleContext context) {
        this.context = context;
        Thread reader = new Thread(this::readLoop, "polychat-console");
        reader.setDaemon(true);
        reader.start();
    }

    /** Reads lines until the console closes. Runs on the console thread. */
    private void readLoop() {
        BufferedReader console = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        String line;
        try {
            while ((line = console.readLine()) != null) {
                handle(line);
            }
            LOG.info("Console closed, no more console commands");
        } catch (IOException e) {
            LOG.warn("Console input failed, no more console commands", e);
        }
    }

    /** Runs one typed line. Runs on the console thread. */
    private void handle(String line) {
        if (line.trim().isEmpty()) {
            return;
        }
        String[] words = line.trim().split("\\s+");
        if (words[0].equals("reload")) {
            context.reload().whenComplete((results, error) -> printReload(results, error));
            return;
        }
        if (!words[0].equals("run") || words.length < 3) {
            System.out.println("Usage: run <server> <name> [args...], or: reload");
            return;
        }
        String server = words[1];
        String name = words[2];
        List<String> args = Arrays.asList(words).subList(3, words.length);
        CompletableFuture<C2SCommandResult> result = context.runCommand(server, name, name + " $args", args);

        result.whenComplete((answer, error) -> {
            if (error != null) {
                System.out.println(server + " " + name + " failed: " + error.getMessage());
                return;
            }
            System.out.println(server + " " + name + (answer.isOk() ? ":" : " (error):"));
            System.out.println(answer.getOutput());
            if (answer.isTruncated()) {
                System.out.println("Answer cut short");
            }
        });
    }

    /**
     * Prints how a reload went: one line for each module the hub runs, in config's order. Runs on the hub thread.
     *
     * @param results one result for each module; null when there is an error.
     * @param error why there are no results; null when there are.
     */
    private static void printReload(List<ReloadResult> results, Throwable error) {
        if (error != null) {
            System.out.println("reload failed: " + error.getMessage());
            return;
        }
        for (ReloadResult result : results) {
            if (!result.isOk()) {
                String why = result.getReason() == null ? "no reason given" : result.getReason();
                System.out.println(result.getModule() + ": not reloaded, the old settings stay in use: " + why);
            } else if (result.getNeedRestart().isEmpty()) {
                System.out.println(result.getModule() + ": reloaded");
            } else {
                System.out
                        .println(result.getModule() + ": reloaded. Changed, but only used after a restart of the hub: "
                                + String.join(", ", result.getNeedRestart()));
            }
        }
    }
}