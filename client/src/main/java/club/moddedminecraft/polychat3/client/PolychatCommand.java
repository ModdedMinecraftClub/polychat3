package club.moddedminecraft.polychat3.client;

import club.moddedminecraft.polychat3.core.Protocol;

import computer.heather.goagnostic.api.annotations.Command;
import computer.heather.goagnostic.api.annotations.Command.Argument;
import computer.heather.goagnostic.api.annotations.Command.Executes;
import computer.heather.goagnostic.api.annotations.Command.Require;
import computer.heather.goagnostic.api.command.CommandContext;
import computer.heather.goagnostic.api.command.CommandSource;
import computer.heather.goagnostic.api.command.args.ArgumentType;
import computer.heather.goagnostic.api.util.player.Player;

@Command(name = "polychat") 
public class PolychatCommand {

    //Command players use to silence Polychat messages
    @Command(name = "silence")
    public static class Silence {

        @Require
        public static boolean checkPermission(CommandContext ctx) {
            //Only players can use this
            return ctx.source.isPlayer();
        }

        @Executes
        //No args for this one, it's just a toggle
        public static void execute(CommandContext ctx) {
            if (!(ctx.source instanceof Player)) {
                ctx.source.sendMessage("Only players can use this command.");
                return;
            }
            Player player = (Player) ctx.source;
            PolychatClient mod = PolychatClient.instance();
            boolean silenced = mod.audience().toggle(player.getUUID());
            if (silenced) {
                ctx.source.sendMessage("Polychat messages silenced. Use /polychat silence again to show them again.");
            } else {
                ctx.source.sendMessage("Polychat messages shown again.");
            }
        }

    }


    @Command(name = "mute")
    public static class Mute {

        @Require
        public static boolean checkPermission(CommandContext ctx) {
            //2 is default op level
            return ctx.source.permissionLevel() >= 2;
        }

        //Mute command takes one arg (unless we have temp mutes added?)
        @Argument(name = "player", type = ArgumentType.PLAYER)
        @Executes
        public static void execute(CommandContext ctx) {
            // @Require should already refuse this, but Forge 1.7.10 never calls it, so the check is made here too
            if (!checkPermission(ctx)) {
                ctx.source.sendMessage("You do not have permission to use this command.");
                return;
            }
            
            //Here's how we'd retrieve that!
            Player player = ctx.getArgument("player");
            PolychatClient mod = PolychatClient.instance();
            if (mod.mutes().isMuted(player.getUUID())) {
                ctx.source.sendMessage("Player " + player.getName() + " is already muted.");
                return;
            }
            mod.session().mute(player.getUUID(), true, by(ctx.source));
            ctx.source.sendMessage("Player " + player.getName() + " has been muted.");
        }

    }

    @Command(name = "unmute")
    public static class Unmute {

        @Require
        public static boolean checkPermission(CommandContext ctx) {
            //2 is default op level
            return ctx.source.permissionLevel() >= 2;
        }

        //Unmute command takes one arg (unless we have temp mutes added?)
        @Argument(name = "player", type = ArgumentType.PLAYER)
        @Executes
        public static void execute(CommandContext ctx) {
            // @Require should already refuse this, but Forge 1.7.10 never calls it, so the check is made here too
            if (!checkPermission(ctx)) {
                ctx.source.sendMessage("You do not have permission to use this command.");
                return;
            }

            Player player = ctx.getArgument("player");
            PolychatClient mod = PolychatClient.instance();
            if (!mod.mutes().isMuted(player.getUUID())) {
                ctx.source.sendMessage("Player " + player.getName() + " is not muted.");
                return;
            }
            mod.session().mute(player.getUUID(), false, by(ctx.source));
            ctx.source.sendMessage("Player " + player.getName() + " has been unmuted.");
        }

    }

    //Bans a player on every server on the network. The hub does the banning: this only tells it
    @Command(name = "ban")
    public static class Ban {

        @Require
        public static boolean checkPermission(CommandContext ctx) {
            //2 is default op level
            return ctx.source.permissionLevel() >= 2;
        }

        //A name, not PLAYER: the player need not be online, here or anywhere
        @Argument(name = "player", type = ArgumentType.WORD)
        @Argument(name = "reason", type = ArgumentType.GREEDY_STRING)
        @Executes
        public static void execute(CommandContext ctx) {
            // @Require should already refuse this, but Forge 1.7.10 never calls it, so the check is made here too
            if (!checkPermission(ctx)) {
                ctx.source.sendMessage("You do not have permission to use this command.");
                return;
            }
            String name = ctx.getArgument("player");
            // Everything typed after the name, which can end in spaces
            String typed = ctx.getArgument("reason");
            String reason = typed.trim();
            // The hub ignores a frame with a bad name or reason and says nothing, so they are refused here
            if (!Protocol.PLAYER_NAME.matcher(name).matches()) {
                ctx.source.sendMessage("That is not a Minecraft name.");
                return;
            }
            if (!Protocol.REASON.matcher(reason).matches()) {
                ctx.source.sendMessage("That is not a valid reason: 1 to 200 characters and no @.");
                return;
            }
            PolychatClient.instance().session().ban(name, true, reason, by(ctx.source));
            // "Sent", not "banned": the hub decides, and with the hub away the frame waits for it
            ctx.source.sendMessage("Sent the ban of " + name + " to the hub: " + reason);
        }

    }

    //Unbans a player on every server on the network
    @Command(name = "unban")
    public static class Unban {

        @Require
        public static boolean checkPermission(CommandContext ctx) {
            //2 is default op level
            return ctx.source.permissionLevel() >= 2;
        }

        @Argument(name = "player", type = ArgumentType.WORD)
        @Executes
        public static void execute(CommandContext ctx) {
            // @Require should already refuse this, but Forge 1.7.10 never calls it, so the check is made here too
            if (!checkPermission(ctx)) {
                ctx.source.sendMessage("You do not have permission to use this command.");
                return;
            }
            String name = ctx.getArgument("player");
            if (!Protocol.PLAYER_NAME.matcher(name).matches()) {
                ctx.source.sendMessage("That is not a Minecraft name.");
                return;
            }
            // An unban carries no reason: the protocol wants empty text there
            PolychatClient.instance().session().ban(name, false, "", by(ctx.source));
            ctx.source.sendMessage("Sent the unban of " + name + " to the hub.");
        }

    }

    //Warns a player. The hub records it and has the player told, now or when they next join
    @Command(name = "warn")
    public static class Warn {

        @Require
        public static boolean checkPermission(CommandContext ctx) {
            //2 is default op level
            return ctx.source.permissionLevel() >= 2;
        }

        @Argument(name = "player", type = ArgumentType.WORD)
        @Argument(name = "reason", type = ArgumentType.GREEDY_STRING)
        @Executes
        public static void execute(CommandContext ctx) {
            // @Require should already refuse this, but Forge 1.7.10 never calls it, so the check is made here too
            if (!checkPermission(ctx)) {
                ctx.source.sendMessage("You do not have permission to use this command.");
                return;
            }
            String name = ctx.getArgument("player");
            String typed = ctx.getArgument("reason");
            String reason = typed.trim();
            if (!Protocol.PLAYER_NAME.matcher(name).matches()) {
                ctx.source.sendMessage("That is not a Minecraft name.");
                return;
            }
            if (!Protocol.REASON.matcher(reason).matches()) {
                ctx.source.sendMessage("That is not a valid reason: 1 to 200 characters and no @.");
                return;
            }
            PolychatClient.instance().session().warn(name, reason, by(ctx.source));
            ctx.source.sendMessage("Sent the warn for " + name + " to the hub: " + reason);
        }

    }

    /** Who ran a command, as the protocol's by: the staff member's UUID, or "console" for the console or RCON. */
    private static String by(CommandSource source) {
        if (source instanceof Player) {
            return ((Player) source).getUUID();
        } else {
            return "console";
        }
    }

}
