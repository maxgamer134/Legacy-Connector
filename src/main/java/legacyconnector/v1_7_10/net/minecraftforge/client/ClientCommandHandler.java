package legacyconnector.v1_7_10.net.minecraftforge.client;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.command.ICommand;

/**
 * Commands that run on the client only (never sent to the server). Mods register them here; they are kept for the chat bridge. A
 * {@code CommandHandler} as in Forge (mods hold it as one: a method reference to {@code CommandHandler.registerCommand} bound to
 * {@code instance}), but its commands never reach the server's dispatcher.
 */
public class ClientCommandHandler extends legacyconnector.v1_7_10.net.minecraft.command.CommandHandler {
    public static final ClientCommandHandler instance = new ClientCommandHandler();

    private final List<ICommand> commands = new ArrayList<>();
    private final java.util.Map<String, ICommand> byName = new java.util.LinkedHashMap<>();

    @Override
    public ICommand registerCommand(ICommand command) {
        commands.add(command);
        byName.put(command.getCommandName(), command);
        List<?> aliases = command.getCommandAliases();
        if (aliases != null) for (Object alias : aliases) byName.put(String.valueOf(alias), command);
        return command;
    }

    @Override
    public java.util.Map getCommands() {
        return byName;
    }

    @Override
    public List getPossibleCommands(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender, String prefix) {
        List<String> out = new ArrayList<>();
        for (String name : byName.keySet()) if (name.startsWith(prefix)) out.add(name);
        return out;
    }

    @Override
    public List getPossibleCommands(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender) {
        return new ArrayList<>(commands);
    }

    public List<ICommand> mcc$commands() {
        return commands;
    }

    @Override
    public int executeCommand(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender, String message) {
        String line = message.startsWith("/") ? message.substring(1) : message;
        String[] parts = line.split(" ");
        if (parts.length == 0) return 0;
        for (ICommand command : commands) {
            if (command.getCommandName().equalsIgnoreCase(parts[0])) {
                command.processCommand(sender, java.util.Arrays.copyOfRange(parts, 1, parts.length));
                return 1;
            }
        }
        return 0;
    }
}
