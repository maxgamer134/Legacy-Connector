package legacyconnector.v1_7_10.net.minecraft.command.server;

import legacyconnector.v1_7_10.net.minecraft.command.CommandBase;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;

/**
 * Base of the 1.7.10 server commands the modern game already implements ({@code ban}, {@code tp}, {@code whitelist}...): the line is
 * run by the modern command dispatcher as the sender, who gets the output; old arguments are translated. Mods subclass the
 * original command classes to hook {@code processCommand} or only name them.
 */
public abstract class ServerCommandDelegate extends CommandBase {
    private final String name;
    private final int level;
    private final String usage;
    /** The line this command is running. */
    private String running;

    protected ServerCommandDelegate(String name, int level) {
        this.name = name;
        this.level = level;
        this.usage = "commands." + name + ".usage";
    }

    /** Whether the online player of that name is an operator. */
    protected static boolean mcc$isOperator(String name) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return false;
        var player = server.getPlayerList().getPlayerByName(name);
        return player != null && server.getPlayerList().isOp(player.getGameProfile());
    }

    /** Rewrites the 1.7.10 arguments into what the modern command takes (identity by default). */
    protected String[] mcc$translateArguments(String[] args) {
        return args;
    }

    @Override
    public String getCommandName() {
        return name;
    }

    @Override
    public int getRequiredPermissionLevel() {
        return level;
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return usage;
    }

    /** Whether the command runs here: the game no longer has it, so the line must not go there. */
    public boolean mcc$runsHere() {
        return false;
    }

    /** The line the game runs: the name and the arguments, translated from the old form when it runs. */
    public String mcc$line(String[] args) {
        args = mcc$translateArguments(args);
        return name + (args.length == 0 ? "" : " " + String.join(" ", args));
    }

    protected static String[] mcc$players() {
        var server = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.getServer();
        return server == null ? new String[0] : server.getAllUsernames();
    }

    /** Asks no permission, as 1.7.10 did here: the command handler asked before. */
    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        String line = mcc$line(args);
        if (line.equals(running)) return; // a mod's subclass registered in the place of the game's command: the line comes back here
        String outer = running;
        running = line;
        try {
            org.kylebeep.legacyconnector.v1_7_10.bridge.OldCommands1710.run(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer(), sender,
                    line, Math.max(level, 2)); // some that anybody could use ask for 2 now
        } finally {
            running = outer;
        }
    }

    @Override
    public java.util.List addTabCompletionOptions(ICommandSender sender, String[] args) {
        return args.length > 0 && isUsernameIndex(args, args.length - 1) ? getListOfStringsMatchingLastWord(args, mcc$players()) : null;
    }
}
