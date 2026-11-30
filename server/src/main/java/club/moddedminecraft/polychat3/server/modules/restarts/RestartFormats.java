package club.moddedminecraft.polychat3.server.modules.restarts;

/** The text the restarts module shows to players. */
final class RestartFormats {
    private RestartFormats() {
    }

    /**
     * The warning a server's players see before its restart, for example "This server restarts in 5 minutes".
     * Minutes and seconds are both named only when neither is zero.
     *
     * @param seconds the time left; less than 1 is said as 1 second.
     */
    static String warning(long seconds) {
        long left = Math.max(1, seconds);
        long minutes = left / 60;
        long rest = left % 60;
        StringBuilder text = new StringBuilder("This server restarts in ");
        if (minutes > 0) {
            text.append(count(minutes, "minute"));
        }
        if (minutes > 0 && rest > 0) {
            text.append(' ');
        }
        if (rest > 0) {
            text.append(count(rest, "second"));
        }
        return text.toString();
    }

    /** A number and its unit, with an s unless the number is 1: "1 minute", "30 seconds". */
    private static String count(long number, String unit) {
        return number + " " + unit + (number == 1 ? "" : "s");
    }
}
