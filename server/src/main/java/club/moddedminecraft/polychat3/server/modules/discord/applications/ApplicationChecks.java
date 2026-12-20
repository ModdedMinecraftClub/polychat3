package club.moddedminecraft.polychat3.server.modules.discord.applications;

import java.util.List;

import club.moddedminecraft.polychat3.core.Protocol;
import club.moddedminecraft.polychat3.server.modules.discord.ModerationFormats;

/**
 * Checks what the Apply form sent back. The form itself asks for a name of 1 to 16 characters, one server and one
 * file, but only the applicant's own Discord holds them to that, so nothing is trusted.
 */
final class ApplicationChecks {
    private ApplicationChecks() {
    }

    /**
     * @param config the "applications" object in use.
     * @param name what was typed as the Minecraft name, without spaces round it; null when the form held none.
     * @param chosen the ids picked from the list of servers.
     * @param files how many files came with the form.
     * @param image whether the file is an image; ignored unless files is 1.
     * @param bytes the file's size; ignored unless files is 1.
     * @param limit the largest file the bot may post in this Discord server, in bytes.
     * @return the reply that tells the applicant why the form can't be used, or null when it can.
     */
    static String refusal(ApplicationsConfig config, String name, List<String> chosen, int files, boolean image,
            long bytes, long limit) {
        // The name ends up in a game server's console command
        if (name == null || !Protocol.PLAYER_NAME.matcher(name).matches()) {
            return ModerationFormats.notAName();
        }
        if (chosen.size() != 1 || config.server(chosen.get(0)) == null) {
            return ApplicationFormats.notAServer();
        }
        if (files != 1) {
            return ApplicationFormats.oneScreenshot();
        }
        if (!image) {
            return ApplicationFormats.notAnImage();
        }
        // The bot posts the screenshot again in the staff channel, which Discord refuses for a file too large
        if (bytes > limit) {
            return ApplicationFormats.tooLarge(limit);
        }
        return null;
    }
}
