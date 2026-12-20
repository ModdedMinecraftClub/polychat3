package club.moddedminecraft.polychat3.server.modules.discord.applications;

/**
 * One application to join a game server. Never changed: every method that looks like a change gives back a new
 * application and leaves this one as it was, so a thread that holds one can read it without a lock.
 */
public final class Application {
    private final int number;
    private final String user;
    private final String name;
    private final String server;
    private final long at;
    private final ApplicationStatus status;
    private final String decidedBy;
    private final long decidedAt;
    private final String reason;
    private final PromotionState promotion;
    private final String staffMessage;

    /**
     * A new application, which is pending.
     *
     * @param number its number, from 1.
     * @param user the applicant's Discord user id.
     * @param name the applicant's Minecraft name.
     * @param server the id of the game server they want to join.
     * @param at now, in seconds since the start of 1970.
     */
    public Application(int number, String user, String name, String server, long at) {
        this(number, user, name, server, at, ApplicationStatus.PENDING, null, 0, null, PromotionState.NONE, null);
    }

    /** Every field, in the order they are declared. Only the methods below use it, each to change one or two. */
    private Application(int number, String user, String name, String server, long at, ApplicationStatus status,
            String decidedBy, long decidedAt, String reason, PromotionState promotion, String staffMessage) {
        this.number = number;
        this.user = user;
        this.name = name;
        this.server = server;
        this.at = at;
        this.status = status;
        this.decidedBy = decidedBy;
        this.decidedAt = decidedAt;
        this.reason = reason;
        this.promotion = promotion;
        this.staffMessage = staffMessage;
    }

    /** @return its number, from 1. The buttons under the staff post carry it. */
    public int getNumber() {
        return number;
    }

    /** @return the applicant's Discord user id. */
    public String getUser() {
        return user;
    }

    /** @return the applicant's Minecraft name. */
    public String getName() {
        return name;
    }

    /** @return the id of the game server they want to join. */
    public String getServer() {
        return server;
    }

    /** @return when they applied, in seconds since the start of 1970. */
    public long getAt() {
        return at;
    }

    /** @return where it stands. */
    public ApplicationStatus getStatus() {
        return status;
    }

    /** @return the Discord user id of the staff member who approved or rejected it, or null while it is pending. */
    public String getDecidedBy() {
        return decidedBy;
    }

    /** @return when it was approved or rejected, in seconds since the start of 1970, or 0 while it is pending. */
    public long getDecidedAt() {
        return decidedAt;
    }

    /** @return why it was rejected, in one line, or null if it wasn't. */
    public String getReason() {
        return reason;
    }

    /** @return how far the promote command has got. */
    public PromotionState getPromotion() {
        return promotion;
    }

    /** @return the id of the staff channel's message about it, or null until the bot has posted that. */
    public String getStaffMessage() {
        return staffMessage;
    }

    /**
     * @param id the id of the staff channel's message about this application.
     * @return this application with that message id.
     */
    public Application withStaffMessage(String id) {
        return new Application(number, user, name, server, at, status, decidedBy, decidedAt, reason, promotion, id);
    }

    /**
     * @param state how far the promote command has got.
     * @return this application with that promotion state.
     */
    public Application withPromotion(PromotionState state) {
        return new Application(number, user, name, server, at, status, decidedBy, decidedAt, reason, state,
                staffMessage);
    }

    /**
     * @param by the Discord user id of the staff member who approved it.
     * @param when now, in seconds since the start of 1970.
     * @return this application as approved, with its promotion waiting for the game server.
     */
    public Application approved(String by, long when) {
        return new Application(number, user, name, server, at, ApplicationStatus.APPROVED, by, when, null,
                PromotionState.WAITING, staffMessage);
    }

    /**
     * @param by the Discord user id of the staff member who rejected it.
     * @param when now, in seconds since the start of 1970.
     * @param why the reason, in one line.
     * @return this application as rejected. Nothing is promoted.
     */
    public Application rejected(String by, long when, String why) {
        return new Application(number, user, name, server, at, ApplicationStatus.REJECTED, by, when, why,
                PromotionState.NONE, staffMessage);
    }
}
