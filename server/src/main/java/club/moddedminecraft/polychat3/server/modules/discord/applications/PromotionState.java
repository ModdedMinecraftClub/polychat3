package club.moddedminecraft.polychat3.server.modules.discord.applications;

import com.google.gson.annotations.SerializedName;

/** How far the promote command of an application has got on its game server. */
public enum PromotionState {
    /** There is nothing to run: the application is pending or was rejected. */
    @SerializedName("none")
    NONE,
    /** Approved, and the game server has not answered the command yet, for example because it is offline. */
    @SerializedName("waiting")
    WAITING,
    /** The game server ran the command. */
    @SerializedName("done")
    DONE,
    /** The game server answered that the command failed. Staff put it right by hand. */
    @SerializedName("failed")
    FAILED
}
