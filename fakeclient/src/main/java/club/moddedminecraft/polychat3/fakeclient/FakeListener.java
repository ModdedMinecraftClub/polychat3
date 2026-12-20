package club.moddedminecraft.polychat3.fakeclient;

import java.util.List;

import club.moddedminecraft.polychat3.core.client.ClientSession;
import club.moddedminecraft.polychat3.core.client.MessageListener;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CChatMessage;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerJoin;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CPlayerLeave;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CRunCommand;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerEntry;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CServerStatus;
import club.moddedminecraft.polychat3.core.payloads.s2c.S2CSystemMessage;

/** Prints what the hub sends, as a game would show it to its players. Runs on the session's thread. */
final class FakeListener implements MessageListener {
    // Set once, before the session starts
    private ClientSession session;

    /** The session and the listener each need the other, so the session is set right after both are built. */
    void setSession(ClientSession session) {
        this.session = session;
    }

    @Override
    public void chatMessage(S2CChatMessage message) {
        System.out.println("[" + message.getServerName() + "] " + message.getPlayer() + ": "
                + message.getMessage());
    }

    @Override
    public void servers(List<S2CServerEntry> servers) {
        for (S2CServerEntry server : servers) {
            // Both are empty until the server has sent a serverInfo
            String runs = server.getMinecraft().isEmpty() ? ""
                    : ", " + server.getLoader() + " " + server.getMinecraft();
            System.out.println("* " + server.getId() + " (" + server.getName() + ") " + server.getState() + ", "
                    + server.getPlayers().size() + " online" + runs);
        }
    }

    @Override
    public void serverStatus(S2CServerStatus message) {
        System.out.println("* " + message.getServerName() + " is now " + message.getState());
    }

    @Override
    public void playerJoin(S2CPlayerJoin message) {
        System.out.println("* " + message.getPlayer() + " joined " + message.getServerName());
    }

    @Override
    public void playerLeave(S2CPlayerLeave message) {
        System.out.println("* " + message.getPlayer() + " left " + message.getServerName());
    }

    @Override
    public void systemMessage(S2CSystemMessage message) {
        System.out.println("! " + message.getMessage());
    }

    /**
     * Pretends to run the command and answers at once: ok unless the command starts with "fail", so the hub's
     * failed path can be tried too. "lines 200" answers with that many lines, to try long output.
     */
    @Override
    public void runCommand(S2CRunCommand message) {
        String line = message.commandLine(null);
        System.out.println("> " + line);
        boolean ok = !line.startsWith("fail");
        String output = ok ? "Fake output of: " + line : "Fake failure of: " + line;
        if (line.matches("lines \\d{1,5}")) {
            StringBuilder lines = new StringBuilder();
            for (int i = 1; i <= Integer.parseInt(line.substring("lines ".length())); i++) {
                lines.append("Fake line ").append(i).append(" of a long answer\n");
            }
            output = lines.toString();
        }
        session.commandResult(message.getId(), ok, output);
    }
}
