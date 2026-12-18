package org.kylepitcock.legacyconnector.v1_12_2.bridge;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.command.CommandHandler;
import legacyconnector.v1_12_2.net.minecraft.command.ICommand;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextFormatting;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.12.2 commands on the modern server: each command the server's {@link CommandHandler} registered becomes a Brigadier literal
 * (and one per alias) with one greedy argument split on spaces, which is the {@code String[] args} the legacy command expects;
 * permissions are the command's own {@code checkPermission}, tab completion its {@code getTabCompletions}. The commands are added
 * when the server's commands are built and, for later registrations, at once.
 */
public final class CommandBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Commands");
    private static boolean listening;
    /** The literals this bridge added, so a legacy command never takes over a modern command of the same name. */
    private static final Set<String> OURS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private CommandBridge1122() {}

    static {
        // 1.12's own command messages, which the modern language files do not have
        Map<String, String> en = org.kylepitcock.legacyconnector.core.pack.GeneratedTranslations.table("en_us");
        String[][] keys = {
                {"commands.generic.usage", "Usage: %s"},
                {"commands.generic.notFound", "Unknown command. Try /help for a list of commands"},
                {"commands.generic.permission", "You do not have permission to use this command"},
                {"commands.generic.exception", "An unknown error occurred while attempting to perform this command"},
                {"commands.generic.player.notFound", "Player '%s' cannot be found"},
                {"commands.generic.player.unspecified", "You must specify which player you wish to perform this command on."},
                {"commands.generic.entity.notFound", "Entity '%s' cannot be found"},
                {"commands.generic.num.invalid", "'%s' is not a valid number"},
                {"commands.generic.num.tooSmall", "The number you have entered (%s) is too small, it must be at least %s"},
                {"commands.generic.num.tooBig", "The number you have entered (%s) is too big, it must be at most %s"},
                {"commands.generic.boolean.invalid", "'%s' is not true or false"},
                {"commands.generic.double.tooSmall", "The number you have entered (%s) is too small, it must be at least %s"},
                {"commands.generic.double.tooBig", "The number you have entered (%s) is too big, it must be at most %s"}};
        for (String[] k : keys) en.putIfAbsent(k[0], k[1]);
    }

    // ------------------------------------------------------------------ registration

    /** A command a handler registered: the server's commands become modern commands. */
    public static void registered(CommandHandler handler, ICommand command) {
        if (handler != MinecraftServer.mcc$instance().getCommandManager()) return; // the client's handler and mods' own ones only keep it
        ensureListener();
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        server.execute(() -> {
            register(server.getCommands().getDispatcher(), command);
            for (var p : server.getPlayerList().getPlayers()) server.getCommands().sendCommands(p);
        });
    }

    private static synchronized void ensureListener() {
        if (listening) return;
        listening = true;
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class, e -> {
            OURS.clear();
            if (!(MinecraftServer.mcc$instance().getCommandManager() instanceof CommandHandler handler)) return;
            for (ICommand c : handler.mcc$commands()) register(e.getDispatcher(), c);
        });
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher, ICommand command) {
        List<String> names = new ArrayList<>();
        try {
            names.add(command.getName());
            List<String> aliases = command.getAliases();
            if (aliases != null) names.addAll(aliases);
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Cannot read the name of legacy command {}: {}", command.getClass().getName(), e.toString());
        }
        for (String name : names) {
            if (name == null || name.isEmpty() || name.indexOf(' ') >= 0) continue;
            if (dispatcher.getRoot().getChild(name) != null && !OURS.contains(name)) {
                LOG.info("Legacy command /{} ({}) is not added: a modern command has that name", name, command.getClass().getName());
                continue;
            }
            OURS.add(name);
            dispatcher.register(literal(name, command));
        }
    }

    /** Attach a legacy handler beneath a native command; keep the native child if both have the same name. */
    public static void registerSubcommand(CommandDispatcher<CommandSourceStack> dispatcher, String parent, String name, ICommand command) {
        var root = dispatcher.getRoot().getChild(parent);
        if (root != null && root.getChild(name) == null) root.addChild(literal(name, command).build());
    }

    /** The native permission node of a command ({@code <modid>.command.<name>}; default: the command's own {@code checkPermission}). */
    static String nodeOf(ICommand command) {
        String name;
        try {
            name = command.getName();
        } catch (RuntimeException | LinkageError e) {
            name = command.getClass().getSimpleName();
        }
        var owner = org.kylepitcock.legacyconnector.v1_7_10.entity.LegacyHosts.ownerOf(command.getClass());
        return org.kylepitcock.legacyconnector.core.permission.NativePermissions.nodeName(owner == null ? "legacyconnector" : owner.legacyId, "command." + name);
    }

    private static LiteralArgumentBuilder<CommandSourceStack> literal(String name, ICommand command) {
        try {
            org.kylepitcock.legacyconnector.core.permission.NativePermissions.declare(nodeOf(command), "Use the legacy command /" + name,
                    player -> command.checkPermission(MinecraftServer.mcc$instance(), sender(player.createCommandSourceStack())));
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("No permission node for /{}", name, e);
        }
        return Commands.literal(name)
                .requires(src -> allowed(src, command))
                .executes(ctx -> run(ctx, command, new String[0]))
                .then(Commands.argument("args", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> {
                            String remaining = builder.getRemaining();
                            String[] args = remaining.split(" ", -1);
                            var sub = builder.createOffset(builder.getStart() + remaining.lastIndexOf(' ') + 1);
                            try {
                                ICommandSender sender = sender(ctx.getSource());
                                List<String> completions = command.getTabCompletions(MinecraftServer.mcc$instance(), sender, args, sender.getPosition());
                                if (completions != null) for (String s : completions) sub.suggest(s);
                            } catch (RuntimeException | LinkageError e) {
                                // no suggestions
                            }
                            return sub.buildFuture();
                        })
                        .executes(ctx -> run(ctx, command, StringArgumentType.getString(ctx, "args").trim().split(" +"))));
    }

    private static boolean allowed(CommandSourceStack src, ICommand command) {
        try {
            if (src.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                Boolean native_ = org.kylepitcock.legacyconnector.core.permission.NativePermissions.query(player, nodeOf(command));
                if (native_ != null) return native_;
            }
            return command.checkPermission(MinecraftServer.mcc$instance(), sender(src));
        } catch (RuntimeException | LinkageError e) {
            return src.hasPermission(4);
        }
    }

    private static int run(CommandContext<CommandSourceStack> ctx, ICommand command, String[] args) {
        ICommandSender sender = sender(ctx.getSource());
        var lock = org.kylepitcock.legacyconnector.core.LegacyModLocks.of(command);
        lock.lock();
        try {
            // Forge's CommandEvent: mods may cancel the command, change its arguments or report an exception instead
            var event = new legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent(command, sender, args);
            if (legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) {
                if (event.getException() instanceof Exception thrown) throw thrown;
                return 1;
            }
            String[] params = event.getParameters();
            int target = usernameIndex(command, params);
            if (target < 0) {
                command.execute(MinecraftServer.mcc$instance(), sender, params);
                return 1;
            }
            // 1.12's CommandHandler: a selector for several entities where the command takes a name runs the command once per entity
            String selector = params[target];
            var entities = legacyconnector.v1_12_2.net.minecraft.command.EntitySelector.matchEntities(sender, selector,
                    legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
            if (entities.isEmpty()) throw new legacyconnector.v1_12_2.net.minecraft.command.PlayerNotFoundException("commands.generic.selector.notFound", selector);
            int done = 0;
            try {
                for (var entity : entities) {
                    params[target] = entity.getCachedUniqueIdString();
                    try {
                        command.execute(MinecraftServer.mcc$instance(), sender, params);
                        done++;
                    } catch (Exception | LinkageError e) {
                        if (e instanceof RuntimeException || e instanceof LinkageError) LOG.error("Legacy command /{} failed", ctx.getInput(), e);
                        ctx.getSource().sendFailure(errorText(e).mcc$modern());
                    }
                }
            } finally {
                params[target] = selector;
            }
            return done;
        } catch (Exception | LinkageError e) {
            if (e instanceof RuntimeException || e instanceof LinkageError) {
                LOG.error("Legacy command /{} failed", ctx.getInput(), e);
            }
            ctx.getSource().sendFailure(errorText(e).mcc$modern());
            return 0;
        } finally {
            lock.unlock();
        }
    }

    /** 1.12's CommandHandler.getUsernameIndex: the first argument the command takes a name at that holds a selector for several entities, or -1. */
    static int usernameIndex(ICommand command, String[] args) {
        for (int i = 0; i < args.length; i++) {
            boolean name;
            try {
                name = command.isUsernameIndex(args, i);
            } catch (RuntimeException | LinkageError e) {
                name = false;
            }
            if (name && legacyconnector.v1_12_2.net.minecraft.command.EntitySelector.matchesMultiplePlayers(args[i])) return i;
        }
        return -1;
    }

    /** What 1.12's command handler told the sender about a failed command (the usage, the command's error, or a generic error). */
    public static ITextComponent errorText(Throwable e) {
        TextComponentTranslation text;
        if (isLegacy(e, "net.minecraft.command.WrongUsageException")) {
            text = new TextComponentTranslation("commands.generic.usage", new TextComponentTranslation(String.valueOf(e.getMessage()), errorObjects(e)));
        } else if (isLegacy(e, "net.minecraft.command.CommandException")) {
            text = new TextComponentTranslation(String.valueOf(e.getMessage()), errorObjects(e));
        } else {
            text = new TextComponentTranslation("commands.generic.exception");
        }
        text.getStyle().setColor(TextFormatting.RED);
        return text;
    }

    private static boolean isLegacy(Throwable e, String legacyClass) {
        for (Class<?> c = e.getClass(); c != null; c = c.getSuperclass()) {
            String n = c.getName();
            if (n.equals("legacyconnector_synth.v1_12_2." + legacyClass) || n.equals("legacyconnector.v1_12_2." + legacyClass)) return true;
        }
        return false;
    }

    private static Object[] errorObjects(Throwable e) {
        return e instanceof legacyconnector.v1_12_2.net.minecraft.command.CommandException c ? c.getErrorObjects() : new Object[0];
    }

    // ------------------------------------------------------------------ senders

    static ICommandSender sender(CommandSourceStack source) {
        if (source.getEntity() != null) {
            Entity view = EntityBridge1122.wrap(source.getEntity());
            if (view != null) return view;
        }
        return new SourceSender(source);
    }

    /** The console, a command block or another source without an entity. */
    private record SourceSender(CommandSourceStack source) implements ICommandSender {
        @Override
        public String getName() {
            return source.getTextName();
        }

        @Override
        public void sendMessage(ITextComponent component) {
            if (component != null) source.sendSystemMessage(component.mcc$modern());
        }

        @Override
        public boolean canUseCommand(int permLevel, String commandName) {
            return source.hasPermission(permLevel);
        }

        @Override
        public BlockPos getPosition() {
            var p = source.getPosition();
            return new BlockPos(p.x, p.y, p.z);
        }

        @Override
        public Vec3d getPositionVector() {
            var p = source.getPosition();
            return new Vec3d(p.x, p.y, p.z);
        }

        @Override
        public World getEntityWorld() {
            return WorldBridge1122.wrap(source.getLevel());
        }

        @Override
        public boolean sendCommandFeedback() {
            return true;
        }

        @Override
        public MinecraftServer getServer() {
            return MinecraftServer.mcc$instance();
        }
    }
}
