package legacyconnector.v1_12_2.net.minecraft.command.server;

import legacyconnector.v1_12_2.net.minecraft.command.CommandBase;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;

/**
 * Base of the 1.12.2 server commands the modern game already implements ({@code ban}, {@code op}, {@code whitelist}...): the line is run
 * by the modern command dispatcher as the sender, who gets the output; old arguments are translated. Mods subclass the original
 * command classes to hook {@code execute} or only name them (a server command list, a wrapper that delegates to {@code super}).
 */
public abstract class ServerCommandDelegate extends CommandBase {
    private final String name;
    private final int level;

    protected ServerCommandDelegate(String name, int level) {
        this.name = name;
        this.level = level;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public int getRequiredPermissionLevel() {
        return level;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands." + name + ".usage";
    }

    /** Whether the command runs here: the game no longer has it, so the line must not go there. */
    public boolean mcc$runsHere() {
        return false;
    }

    /** The line the game runs: the name and the arguments, translated from the old form when it runs. */
    public String mcc$line(String[] args) {
        return name + (args.length == 0 ? "" : " " + String.join(" ", args));
    }

    /** Asks no permission, as 1.12.2 did here: the command handler asked before. */
    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        org.kylebeep.legacyconnector.v1_12_2.bridge.OldCommands1122.run(sender, mcc$line(args), Math.max(level, 2)); // some that anybody could use ask for 2 now
    }

    @Override
    public java.util.List<String> getTabCompletions(MinecraftServer server, ICommandSender sender, String[] args,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos targetPos) {
        return args.length > 0 && isUsernameIndex(args, args.length - 1) ? getListOfStringsMatchingLastWord(args, server.getOnlinePlayerNames())
                : java.util.Collections.emptyList();
    }
}
