package club.moddedminecraft.polychat3.server.modules.discord;

/**
 * Turns a Discord message into the one line of plain text the game servers get, as PROTOCOL.md "Text" asks. JDA
 * has already turned mentions into names, custom emoji into {@code :name:} and removed Discord's formatting.
 */
final class Sanitiser {
    private Sanitiser() {
    }

    /**
     * @param text the message's text, already without Discord formatting.
     * @param attachments how many files or images the message carries.
     * @return one line: line breaks and runs of spaces become one space, Minecraft colour codes are removed, and
     *         each attachment shows as {@code [attachment]}. Empty if there is nothing to show.
     */
    static String clean(String text, int attachments) {
        // A § and the character after it is a Minecraft colour code, which a client would act on
        StringBuilder line = new StringBuilder(text.replaceAll("§.?", "").replaceAll("\\s+", " ").trim());
        for (int i = 0; i < attachments; i++) {
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append("[attachment]");
        }
        return line.toString();
    }
}
