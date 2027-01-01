package legacyconnector.v1_7_10.net.minecraft.command;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CommandBridge1710;

/** Command registry of a server view: registering adds the command to the modern dispatcher. */
public class CommandHandler implements ICommandManager {
    /** Commands registered before a server exists (mods do it in init); registered when the server starts. */
    private static final List<ICommand> PENDING = new ArrayList<>();
    private final Map<String, ICommand> commands = new LinkedHashMap<>();
    /** 1.7.10's set of the registered commands (mods that replace a command remove it from both by reflection). */
    private final java.util.Set<ICommand> commandSet = new java.util.LinkedHashSet<>();
    /** The game's own commands as mods look them up: the modern dispatcher has them already. */
    private final java.util.Set<ICommand> mcc$views = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private final net.minecraft.server.MinecraftServer mcc$server;

    public CommandHandler() {
        this(null);
    }

    public CommandHandler(net.minecraft.server.MinecraftServer server) {
        this.mcc$server = server;
    }

    public ICommand registerCommand(ICommand command) {
        mcc$add(command);
        if (mcc$views.contains(command)) return command; // put back by a mod that rebuilt the map
        if (mcc$server != null) CommandBridge1710.register(mcc$server, command);
        else synchronized (PENDING) {
            PENDING.add(command);
        }
        return command;
    }

    private void mcc$add(ICommand command) {
        commands.put(command.getCommandName(), command);
        commandSet.add(command);
        List<?> aliases = command.getCommandAliases();
        if (aliases != null) for (Object a : aliases) {
            String alias = String.valueOf(a);
            ICommand there = commands.get(alias);
            if (there == null || !there.getCommandName().equals(alias)) commands.put(alias, command); // a command's own name goes before another's alias
        }
    }

    protected final void mcc$addView(ICommand command) {
        mcc$views.add(command);
        mcc$add(command);
    }

    /** Registers a command with the server's handler, which gives it to the game too. */
    public static void mcc$register(legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer server, ICommand command) {
        if (server.getCommandManager() instanceof CommandHandler handler) handler.registerCommand(command);
        else CommandBridge1710.register(server.mcc$modern(), command);
    }

    public static void mcc$flushPending(legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer server) {
        List<ICommand> todo;
        synchronized (PENDING) {
            todo = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        for (ICommand c : todo) mcc$register(server, c);
    }

    @Override
    public int executeCommand(ICommandSender sender, String command) {
        String line = command.trim();
        if (line.startsWith("/")) line = line.substring(1);
        String[] parts = line.split(" ");
        ICommand c = commands.get(parts[0]);
        boolean here = c instanceof legacyconnector.v1_7_10.net.minecraft.command.server.ServerCommandDelegate own && own.mcc$runsHere();
        if (mcc$server != null && (c == null || mcc$views.contains(c) && !here)) { // the game's or another mod's
            return org.kylebeep.legacyconnector.v1_7_10.bridge.OldCommands1710.run(mcc$server, sender,
                    c instanceof CommandToggleDownfall t ? t.mcc$line(new String[0]) : line.trim());
        }
        boolean allowed;
        try {
            allowed = c != null && c.canCommandSenderUseCommand(sender);
        } catch (Throwable e) { // told like an error of the command, as in 1.7.10
            mcc$tell(sender, CommandBridge1710.failure(c, e));
            return 0;
        }
        if (!allowed) {
            mcc$tell(sender, net.minecraft.network.chat.Component.translatable(c == null ? "commands.generic.notFound" : "commands.generic.permission"));
            return 0;
        }
        return CommandBridge1710.execute(mcc$server, sender, c, java.util.Arrays.copyOfRange(parts, 1, parts.length), text -> mcc$tell(sender, text));
    }

    private static void mcc$tell(ICommandSender sender, net.minecraft.network.chat.Component text) {
        if (sender != null) sender.addChatMessage(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent.mcc$fromModern(text.copy().withStyle(net.minecraft.ChatFormatting.RED)));
    }

    /** The names a word begins, or what the command offers for the last word of a longer line; null for a command that is not there. */
    @Override
    public List getPossibleCommands(ICommandSender sender, String line) {
        String[] words = line.split(" ", -1);
        if (words.length > 1) {
            ICommand command = commands.get(words[0]);
            return command == null ? null : command.addTabCompletionOptions(sender, java.util.Arrays.copyOfRange(words, 1, words.length));
        }
        List<String> out = new ArrayList<>();
        for (var e : commands.entrySet()) if (CommandBase.doesStringStartWith(words[0], e.getKey()) && (sender == null || e.getValue().canCommandSenderUseCommand(sender))) out.add(e.getKey());
        return out;
    }

    @Override
    public List getPossibleCommands(ICommandSender sender) {
        List<ICommand> out = new ArrayList<>();
        for (ICommand c : commandSet) if (sender == null || c.canCommandSenderUseCommand(sender)) out.add(c);
        return out;
    }

    @Override
    public Map getCommands() {
        return commands;
    }
}
