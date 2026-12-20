package club.moddedminecraft.polychat3.server.modules.discord.applications;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import club.moddedminecraft.polychat3.core.Protocol;
import club.moddedminecraft.polychat3.server.hub.JsonFiles;

/**
 * Every application ever sent in and the id of the message with the Apply button, saved to a JSON file on every
 * change so they survive hub restarts.
 *
 * <p>Discord's threads (a click, a form) and the hub thread (a game server's answer) both use it, so every public
 * method is synchronized: one thread at a time is inside the store. No method calls Discord or the hub while it is
 * inside, since those can take long and the other threads would wait for it.
 */
public final class ApplicationStore {
    private static final Logger LOG = LoggerFactory.getLogger(ApplicationStore.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** What the file holds. */
    private static final class Saved {
        private String applyMessage;
        private List<Application> applications;
    }

    private final Path file;
    /** The id of the message with the Apply button, or null when the bot has not posted one yet. */
    private String applyMessage;
    /** Every application, the oldest first. The one with number n is at index n - 1. */
    private final List<Application> applications = new ArrayList<>();

    public ApplicationStore(Path file) {
        this.file = file;
    }

    /**
     * Reads the file. A missing file means nobody has applied yet.
     *
     * @throws IOException if the file can't be read, isn't the JSON this class writes, or holds an application
     *         that {@link #check} refuses or whose number is not its place in the list.
     */
    public synchronized void load() throws IOException {
        if (Files.notExists(file)) {
            return;
        }
        Saved saved;
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            saved = GSON.fromJson(reader, Saved.class);
        } catch (JsonParseException e) {
            throw new IOException(file + " is not valid JSON: " + e.getMessage(), e);
        }
        if (saved == null || saved.applications == null) {
            throw new IOException(file + " has no list of applications");
        }
        if (saved.applyMessage != null && !saved.applyMessage.matches("\\d+")) {
            throw new IOException(file + " has " + saved.applyMessage + " as the Apply message, which is not an id");
        }
        for (Application entry : saved.applications) {
            if (entry == null) {
                throw new IOException(file + " has null in its list");
            }
            // The buttons under a staff post find their application by its number
            if (entry.getNumber() != applications.size() + 1) {
                throw new IOException(file + " has number " + entry.getNumber() + " where "
                        + (applications.size() + 1) + " belongs");
            }
            try {
                check(entry);
            } catch (IllegalArgumentException e) {
                throw new IOException(file + ", application " + entry.getNumber() + ": " + e.getMessage(), e);
            }
            applications.add(entry);
        }
        applyMessage = saved.applyMessage;
    }

    /**
     * Refuses an application that must not be in the list, whether it came from a form or from a file edited by
     * hand: its values end up in a game's console and in Discord mentions.
     *
     * @throws IllegalArgumentException saying what is wrong with it.
     */
    private static void check(Application application) {
        if (application.getUser() == null || !application.getUser().matches("\\d+")) {
            throw new IllegalArgumentException(application.getUser() + " is not a Discord user id");
        }
        if (application.getName() == null || !Protocol.PLAYER_NAME.matcher(application.getName()).matches()) {
            throw new IllegalArgumentException(application.getName() + " is not a player name");
        }
        if (application.getServer() == null || !Protocol.SERVER_ID.matcher(application.getServer()).matches()) {
            throw new IllegalArgumentException(application.getServer() + " is not a server id");
        }
        if (application.getStatus() == null) {
            throw new IllegalArgumentException("it has no valid status");
        }
        if (application.getPromotion() == null) {
            throw new IllegalArgumentException("it has no valid promotion state");
        }
        if (application.getStatus() != ApplicationStatus.PENDING
                && (application.getDecidedBy() == null || !application.getDecidedBy().matches("\\d+"))) {
            throw new IllegalArgumentException("it doesn't say who decided it");
        }
        if (application.getStatus() == ApplicationStatus.REJECTED
                && (application.getReason() == null || !Protocol.REASON.matcher(application.getReason()).matches())) {
            throw new IllegalArgumentException("it has no valid reason");
        }
        if (application.getStaffMessage() != null && !application.getStaffMessage().matches("\\d+")) {
            throw new IllegalArgumentException(application.getStaffMessage() + " is not a message id");
        }
    }

    /** @return the id of the message with the Apply button, or null when the bot has not posted one yet. */
    public synchronized String getApplyMessage() {
        return applyMessage;
    }

    /**
     * Records the message with the Apply button, and saves.
     *
     * @param id the message's id.
     */
    public synchronized void setApplyMessage(String id) {
        applyMessage = id;
        save();
    }

    /**
     * @param number an application's number.
     * @return that application as it stands now, or null when there is none with that number.
     */
    public synchronized Application get(int number) {
        if (number < 1 || number > applications.size()) {
            return null;
        }
        return applications.get(number - 1);
    }

    /**
     * Records a new application, which is pending and gets the next number, and saves.
     *
     * @param user the applicant's Discord user id.
     * @param name the applicant's Minecraft name.
     * @param server the id of the game server they want to join.
     * @param at now, in seconds since the start of 1970.
     * @return the new application, or null when this user already has a pending application for that server; the
     *         list then stays as it was.
     * @throws IllegalArgumentException if user is not a Discord user id, name not a player name or server not a
     *         server id. The list then stays as it was, so it never holds an application {@link #load} would
     *         refuse.
     */
    public synchronized Application add(String user, String name, String server, long at) {
        for (Application application : applications) {
            if (application.getUser().equals(user) && application.getServer().equals(server)
                    && application.getStatus() == ApplicationStatus.PENDING) {
                return null;
            }
        }
        Application application = new Application(applications.size() + 1, user, name, server, at);
        check(application);
        applications.add(application);
        save();
        return application;
    }

    /**
     * Approves a pending application, and saves. Two staff members who click Approve at the same moment get here one
     * after the other, and the second finds it no longer pending.
     *
     * @param number the application's number.
     * @param by the Discord user id of the staff member who approved it.
     * @param when now, in seconds since the start of 1970.
     * @return the application as approved, or null when there is none with that number or it is not pending any
     *         more; the list then stays as it was.
     * @throws IllegalArgumentException if by is not a Discord user id. The list then stays as it was.
     */
    public synchronized Application approve(int number, String by, long when) {
        Application application = get(number);
        if (application == null || application.getStatus() != ApplicationStatus.PENDING) {
            return null;
        }
        return replace(application.approved(by, when));
    }

    /**
     * Rejects a pending application, and saves.
     *
     * @param number the application's number.
     * @param by the Discord user id of the staff member who rejected it.
     * @param when now, in seconds since the start of 1970.
     * @param why the reason, in one line.
     * @return the application as rejected, or null when there is none with that number or it is not pending any
     *         more; the list then stays as it was.
     * @throws IllegalArgumentException if by is not a Discord user id or why is not a reason. The list then stays
     *         as it was.
     */
    public synchronized Application reject(int number, String by, long when, String why) {
        Application application = get(number);
        if (application == null || application.getStatus() != ApplicationStatus.PENDING) {
            return null;
        }
        return replace(application.rejected(by, when, why));
    }

    /**
     * Records the staff channel's message about an application, and saves.
     *
     * @param number the application's number.
     * @param id the message's id.
     * @return the application with that message, or null when there is none with that number.
     * @throws IllegalArgumentException if id is not a message id. The list then stays as it was.
     */
    public synchronized Application setStaffMessage(int number, String id) {
        Application application = get(number);
        if (application == null) {
            return null;
        }
        return replace(application.withStaffMessage(id));
    }

    /**
     * Records how far the promote command of an approved application has got, and saves.
     *
     * @param number the application's number.
     * @param state how far it has got.
     * @return the application with that state, or null when there is none with that number or it is not
     *         approved; the list then stays as it was.
     * @throws IllegalArgumentException if state is null. The list then stays as it was.
     */
    public synchronized Application setPromotion(int number, PromotionState state) {
        Application application = get(number);
        if (application == null || application.getStatus() != ApplicationStatus.APPROVED) {
            return null;
        }
        return replace(application.withPromotion(state));
    }

    /**
     * The approved applications whose promote command a game server still has to run, for when that server
     * reports that it has started.
     *
     * @param server the game server's id.
     * @return every application for that server whose promotion is waiting, the oldest first. A copy.
     */
    public synchronized List<Application> waiting(String server) {
        List<Application> found = new ArrayList<>();
        for (Application application : applications) {
            if (application.getServer().equals(server) && application.getPromotion() == PromotionState.WAITING) {
                found.add(application);
            }
        }
        return found;
    }

    /**
     * The pending applications staff can't see: the bot recorded them and then never posted them in the staff
     * channel, because Discord refused the post or the hub stopped in between.
     *
     * @return every pending application without a staff message, the oldest first. A copy.
     */
    public synchronized List<Application> unposted() {
        List<Application> found = new ArrayList<>();
        for (Application application : applications) {
            if (application.getStatus() == ApplicationStatus.PENDING && application.getStaffMessage() == null) {
                found.add(application);
            }
        }
        return found;
    }

    /**
     * Puts a changed application in the place of the one with its number, and saves.
     *
     * @return the changed application.
     * @throws IllegalArgumentException if {@link #check} refuses it. The list then stays as it was.
     */
    private Application replace(Application changed) {
        check(changed);
        applications.set(changed.getNumber() - 1, changed);
        save();
        return changed;
    }

    /** Saves everything. A failure is logged and what is in memory stays in use. Only called inside the store. */
    private void save() {
        Saved saved = new Saved();
        saved.applyMessage = applyMessage;
        saved.applications = applications;
        try {
            JsonFiles.write(file, GSON.toJson(saved));
        } catch (IOException e) {
            LOG.error("Couldn't save {}; the change is lost when the hub restarts", file, e);
        }
    }
}
