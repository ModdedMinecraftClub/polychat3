package club.moddedminecraft.polychat3.server.modules.discord.applications;

import com.google.gson.annotations.SerializedName;

/** Where an application stands: every application has exactly one of these at a time. */
public enum ApplicationStatus {
    /** Sent in, and no staff member has decided yet. */
    @SerializedName("pending")
    PENDING,
    /** A staff member approved it. */
    @SerializedName("approved")
    APPROVED,
    /** A staff member rejected it. */
    @SerializedName("rejected")
    REJECTED
}
