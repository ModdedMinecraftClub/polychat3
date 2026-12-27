package club.moddedminecraft.polychat3.server.modules.discord;

import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Reads how long a ban or a mute lasts, as staff type it in Discord: {@code 30m}, {@code 12h}, {@code 7d}, {@code 2w}. */
final class Durations {
    /** A number from 1 to 9999, then m, h, d or w. */
    private static final Pattern DURATION = Pattern.compile("[1-9][0-9]{0,3}[mhdw]");

    private Durations() {
    }

    /**
     * How long that is in seconds, or null when it is not a duration.
     *
     * @param typed what was typed; capitals and spaces around it don't matter.
     */
    static Long seconds(String typed) {
        String text = typed.trim().toLowerCase(Locale.ROOT);
        if (!DURATION.matcher(text).matches()) {
            return null;
        }
        long number = Long.parseLong(text.substring(0, text.length() - 1));
        switch (text.charAt(text.length() - 1)) {
            case 'm':
                return TimeUnit.MINUTES.toSeconds(number);
            case 'h':
                return TimeUnit.HOURS.toSeconds(number);
            case 'd':
                return TimeUnit.DAYS.toSeconds(number);
            default:
                return TimeUnit.DAYS.toSeconds(number) * 7;
        }
    }
}
