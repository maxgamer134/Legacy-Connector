package legacyconnector.v1_12_2.net.minecraft.command;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;

/**
 * Commands by name and alias. The server's handler ({@code MinecraftServer.getCommandManager()}) also gives each command a modern
 * command of the same name ({@code CommandBridge1122}); other handlers (Forge's client command handler) only keep them.
 */
public class CommandHandler implements ICommandManager {
    // Keep builtin commands before later registrations when mods snapshot, clear and rebuild the map.
    private final Map<String, ICommand> commandMap = new LinkedHashMap<>();
    private final Set<ICommand> commandSet = new LinkedHashSet<>();
    /** The game's own commands as mods look them up: the modern dispatcher has them already. */
    private final Set<ICommand> mcc$views = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    @Override
    public int executeCommand(ICommandSender sender, String rawCommand) {
        String raw = rawCommand == null ? "" : rawCommand.trim();
        if (raw.startsWith("/")) raw = raw.substring(1);
        String[] parts = raw.split(" ");
        String[] args = Arrays.copyOfRange(parts, 1, parts.length);
        ICommand command;
        synchronized (this) {
            command = commandMap.get(parts[0]);
        }
        boolean view = command != null && mcc$views.contains(command)
                && !(command instanceof legacyconnector.v1_12_2.net.minecraft.command.server.ServerCommandDelegate own && own.mcc$runsHere());
        if ((command == null || view) && this == MinecraftServer.mcc$instance().getCommandManager() && mcc$running()) { // the game's or another mod's
            return org.kylebeep.legacyconnector.v1_12_2.bridge.OldCommands1122.run(sender,
                    command instanceof legacyconnector.v1_12_2.net.minecraft.command.server.ServerCommandDelegate d ? d.mcc$line(args) : raw);
        }
        if (command == null) {
            sender.sendMessage(error("commands.generic.notFound"));
            sender.setCommandStat(CommandResultStats.Type.SUCCESS_COUNT, 0);
            return 0;
        }
        if (!command.checkPermission(getServer(), sender)) {
            sender.sendMessage(error("commands.generic.permission"));
            sender.setCommandStat(CommandResultStats.Type.SUCCESS_COUNT, 0);
            return 0;
        }
        int target = org.kylebeep.legacyconnector.v1_12_2.bridge.CommandBridge1122.usernameIndex(command, args);
        // Forge's CommandEvent: mods may cancel the command, change its arguments or report an exception instead
        var event = new legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent(command, sender, args);
        if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) {
            if (event.getException() != null) com.google.common.base.Throwables.throwIfUnchecked(event.getException());
            return 1;
        }
        if (event.getParameters() != null) args = event.getParameters();
        int done = 0;
        if (target < 0) {
            sender.setCommandStat(CommandResultStats.Type.AFFECTED_ENTITIES, 1);
            if (tryExecute(sender, args, command, raw)) done++;
        } else {
            // a selector for several entities where the command takes a name: the command runs once per entity
            try {
                String selector = args[target];
                List<String> ids = mcc$selected(sender, selector);
                sender.setCommandStat(CommandResultStats.Type.AFFECTED_ENTITIES, ids.size());
                if (ids.isEmpty()) throw new PlayerNotFoundException("commands.generic.selector.notFound", selector);
                for (String id : ids) {
                    args[target] = id;
                    if (tryExecute(sender, args, command, raw)) done++;
                }
                args[target] = selector;
            } catch (CommandException e) {
                sender.sendMessage(org.kylebeep.legacyconnector.v1_12_2.bridge.CommandBridge1122.errorText(e));
            }
        }
        sender.setCommandStat(CommandResultStats.Type.SUCCESS_COUNT, done);
        return done;
    }

    /** The ids of the entities a selector names. */
    protected List<String> mcc$selected(ICommandSender sender, String selector) throws CommandException {
        List<String> ids = new ArrayList<>();
        for (var entity : EntitySelector.matchEntities(sender, selector, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class)) ids.add(entity.getCachedUniqueIdString());
        return ids;
    }

    private static boolean mcc$running() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer() != null;
    }

    protected boolean tryExecute(ICommandSender sender, String[] args, ICommand command, String input) {
        try {
            command.execute(getServer(), sender, args);
            return true;
        } catch (Throwable e) {
            if (!(e instanceof CommandException)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Commands").warn("Couldn't process command: {}", input, e);
            sender.sendMessage(org.kylebeep.legacyconnector.v1_12_2.bridge.CommandBridge1122.errorText(e));
            return false;
        }
    }

    private static TextComponentTranslation error(String key) {
        TextComponentTranslation text = new TextComponentTranslation(key);
        text.getStyle().setColor(TextFormatting.RED);
        return text;
    }

    protected MinecraftServer getServer() {
        return MinecraftServer.mcc$instance();
    }

    public ICommand registerCommand(ICommand command) {
        mcc$addCommand(command);
        if (mcc$views.contains(command)) return command; // put back by a mod that rebuilt the map
        org.kylebeep.legacyconnector.v1_12_2.bridge.CommandBridge1122.registered(this, command);
        return command;
    }

    /** Add an existing native command's legacy view without re-registering it with Brigadier. */
    protected final void mcc$addCommand(ICommand command) {
        String name = command.getName();
        synchronized (this) {
            commandMap.put(name, command);
            commandSet.add(command);
            List<String> aliases = command.getAliases();
            if (aliases != null) {
                for (String alias : aliases) {
                    ICommand existing = commandMap.get(alias);
                    if (existing == null || !existing.getName().equals(alias)) commandMap.put(alias, command);
                }
            }
        }
    }

    protected final void mcc$addView(ICommand command) {
        mcc$views.add(command);
        mcc$addCommand(command);
    }

    @Override
    public List<String> getTabCompletions(ICommandSender sender, String input, BlockPos pos) {
        String[] parts = (input == null ? "" : input).split(" ", -1);
        String name = parts[0];
        List<String> out = new ArrayList<>();
        if (parts.length == 1) {
            synchronized (this) {
                for (Map.Entry<String, ICommand> e : commandMap.entrySet()) {
                    if (e.getKey().regionMatches(true, 0, name, 0, name.length()) && e.getValue().checkPermission(getServer(), sender)) out.add(e.getKey());
                }
            }
            return out;
        }
        ICommand command;
        synchronized (this) {
            command = commandMap.get(name);
        }
        if (command != null && command.checkPermission(getServer(), sender)) {
            List<String> completions = command.getTabCompletions(getServer(), sender, Arrays.copyOfRange(parts, 1, parts.length), pos);
            if (completions != null) out.addAll(completions);
        }
        return out;
    }

    @Override
    public List<ICommand> getPossibleCommands(ICommandSender sender) {
        List<ICommand> out = new ArrayList<>();
        synchronized (this) {
            for (ICommand c : commandSet) if (c.checkPermission(getServer(), sender)) out.add(c);
        }
        return out;
    }

    @Override
    public synchronized Map<String, ICommand> getCommands() {
        return commandMap;
    }

    /** The commands mods registered, each once. */
    public synchronized List<ICommand> mcc$commands() {
        List<ICommand> out = new ArrayList<>(commandSet);
        out.removeIf(mcc$views::contains);
        return out;
    }
}
