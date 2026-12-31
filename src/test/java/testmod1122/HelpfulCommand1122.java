package testmod1122;

import com.mojang.brigadier.CommandDispatcher;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.command.CommandBase;
import legacyconnector.v1_12_2.net.minecraft.command.ICommand;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import net.minecraft.commands.CommandSourceStack;

/** A command that says how it is used. */
public class HelpfulCommand1122 extends CommandBase {
    @Override public String getName() { return "lamp"; }
    @Override public String getUsage(ICommandSender sender) { return "/lamp <on|off>"; }
    @Override public List<String> getAliases() { return List.of("light"); }
    @Override public boolean checkPermission(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server, ICommandSender sender) { return true; }
    @Override public void execute(legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer server, ICommandSender sender, String[] args)
            throws legacyconnector.v1_12_2.net.minecraft.command.CommandException {
        throw new legacyconnector.v1_12_2.net.minecraft.command.WrongUsageException(getUsage(sender));
    }

    /** Adds the command as the bridge does when the server builds its commands. */
    public static void addTo(CommandDispatcher<CommandSourceStack> dispatcher) throws ReflectiveOperationException {
        var add = Class.forName("org.kylebeep.legacyconnector.v1_12_2.bridge.CommandBridge1122").getDeclaredMethod("register", CommandDispatcher.class, ICommand.class);
        add.setAccessible(true);
        add.invoke(null, dispatcher, new HelpfulCommand1122());
    }
}
