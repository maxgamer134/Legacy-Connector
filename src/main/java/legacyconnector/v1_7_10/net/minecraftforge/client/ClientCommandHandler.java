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
        if (aliases != null) for (Object a : aliases) {
            String alias = String.valueOf(a);
            ICommand there = byName.get(alias);
            if (there == null || !there.getCommandName().equals(alias)) byName.put(alias, command); // a command's own name goes before another's alias
        }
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

    /** 1 for a command that ran, 0 for a line that names none or one a listener of {@code CommandEvent} stopped (it is said then), -1 for one refused or failed. */
    @Override
    public int executeCommand(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender, String message) {
        String line = message.trim();
        if (line.startsWith("/")) line = line.substring(1);
        String[] words = line.split(" ");
        ICommand command = words.length == 0 ? null : byName.get(words[0]);
        if (command == null) return 0;
        try {
            if (!command.canCommandSenderUseCommand(sender)) {
                mcc$answer(sender, net.minecraft.network.chat.Component.translatable("commands.generic.permission"));
                return -1;
            }
            String[] args = java.util.Arrays.copyOfRange(words, 1, words.length);
            var event = new legacyconnector.v1_7_10.net.minecraftforge.event.CommandEvent(command, sender, args);
            if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) {
                if (event.exception != null) throw event.exception;
                return 0;
            }
            command.processCommand(sender, args);
            return 1;
        } catch (Throwable e) { // any error of the command, as Forge
            mcc$answer(sender, org.kylebeep.legacyconnector.v1_7_10.bridge.CommandBridge1710.failure(command, e));
            return -1;
        }
    }

    private static void mcc$answer(legacyconnector.v1_7_10.net.minecraft.command.ICommandSender sender, net.minecraft.network.chat.Component text) {
        sender.addChatMessage(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(text.copy().withStyle(net.minecraft.ChatFormatting.RED)));
    }
}
