package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.command.CommandException;
import legacyconnector.v1_7_10.net.minecraft.command.ICommand;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.LoggerFactory;

/**
 * Legacy {@code ICommand}s become Brigadier literals with one greedy string argument that is split on spaces,
 * which is exactly the {@code String[] args} the legacy command expects; the argument suggests what the command's own
 * {@code addTabCompletionOptions} returns. Players who join afterwards receive the updated command tree automatically.
 */
public final class CommandBridge1710 {
    private CommandBridge1710() {}

    /** The legacy commands of the running server: a data pack reload builds a new dispatcher, they are added to it again. */
    private static final Set<ICommand> REGISTERED = java.util.Collections.synchronizedSet(new java.util.LinkedHashSet<>());
    private static boolean listening;

    public static void register(net.minecraft.server.MinecraftServer server, ICommand command) {
        ensureListener();
        REGISTERED.add(command);
        declarePermission(command);
        addTo(server.getCommands().getDispatcher(), command);
        for (var p : server.getPlayerList().getPlayers()) server.getCommands().sendCommands(p);
    }

    /** The native permission node of a command ({@code <modid>.command.<name>}; default: the command's own check). */
    private static void declarePermission(ICommand command) {
        try {
            org.kylebeep.legacyconnector.core.permission.NativePermissions.declare(nodeOf(command), "Use the legacy command /" + command.getCommandName(),
                    player -> command.canCommandSenderUseCommand(sender(player.createCommandSourceStack())));
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Commands").debug("No permission node for /{}", command, e);
        }
    }

    static String nodeOf(ICommand command) {
        var owner = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.ownerOf(command.getClass());
        return org.kylebeep.legacyconnector.core.permission.NativePermissions.nodeName(owner == null ? "legacyconnector" : owner.legacyId,
                "command." + command.getCommandName());
    }

    private static void addTo(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher, ICommand command) {
        add(dispatcher, command.getCommandName(), command);
        List<?> aliases = command.getCommandAliases();
        if (aliases != null) for (Object alias : aliases) add(dispatcher, String.valueOf(alias), command);
    }

    private static void add(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> dispatcher, String name, ICommand command) {
        dispatcher.register(build(name, command));
        var owner = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.ownerOf(command.getClass());
        if (owner != null) org.kylebeep.legacyconnector.core.CommandOwners.note(name, owner.modernId);
        org.kylebeep.legacyconnector.core.OldCommandHelp.add(dispatcher, name, src -> usage(command, src));
    }

    /** The answer of 1.7.10's {@code /help <command>}: the command's {@code getCommandUsage} as a usage error. */
    static Component usage(ICommand command, CommandSourceStack source) {
        try {
            return errorText(new legacyconnector.v1_7_10.net.minecraft.command.WrongUsageException(command.getCommandUsage(sender(source))));
        } catch (RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/Commands").warn("Cannot read the usage of legacy command {}", command.getClass().getName(), e);
            return Component.translatable("commands.generic.exception");
        }
    }

    /** What 1.7.10's command handler told the sender: a wrong usage is introduced as such, any other error speaks for itself. */
    static Component errorText(CommandException e) {
        Component text = Component.translatable(String.valueOf(e.getMessage()), e.getErrorOjbects());
        return e instanceof legacyconnector.v1_7_10.net.minecraft.command.WrongUsageException ? Component.translatable("commands.generic.usage", text) : text;
    }

    private static synchronized void ensureListener() {
        if (listening) return;
        listening = true;
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener(net.neoforged.neoforge.event.RegisterCommandsEvent.class, e -> {
            List<ICommand> all;
            synchronized (REGISTERED) {
                all = new java.util.ArrayList<>(REGISTERED);
            }
            for (ICommand c : all) {
                try {
                    addTo(e.getDispatcher(), c);
                } catch (RuntimeException | LinkageError ex) {
                    LoggerFactory.getLogger("LegacyConnector/Commands").warn("Could not register legacy command {} again: {}", c, ex.toString());
                }
            }
        });
        bus.addListener(net.neoforged.neoforge.event.server.ServerStoppedEvent.class, e -> REGISTERED.clear());
        org.kylebeep.legacyconnector.core.CommandAnswers.add(player -> usable(player.createCommandSourceStack(), REGISTERED));
    }

    /** The names of the commands the source may use now. */
    static Set<String> usable(CommandSourceStack source, Set<ICommand> commands) {
        List<ICommand> all;
        synchronized (commands) {
            all = new java.util.ArrayList<>(commands);
        }
        Set<String> out = new java.util.HashSet<>();
        for (ICommand c : all) if (canUse(source, c)) out.add(c.getCommandName());
        return out;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> build(String name, ICommand command) {
        return Commands.literal(name)
                .requires(src -> canUse(src, command))
                .executes(ctx -> run(ctx, command, new String[0]))
                .then(Commands.argument("args", StringArgumentType.greedyString())
                        .suggests((ctx, builder) -> suggest(ctx, builder, command))
                        .executes(ctx -> run(ctx, command, StringArgumentType.getString(ctx, "args").trim().split(" +"))));
    }

    /**
     * Tab completion: the command's own {@code addTabCompletionOptions}, asked with the words typed so far (the last one possibly empty, as
     * 1.7.10's chat sent it), and offered as Brigadier suggestions for the word under the cursor. 1.7.10 completed only on Tab; Brigadier asks
     * while typing, so a failing or slow command just offers nothing.
     */
    private static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggest(CommandContext<CommandSourceStack> ctx,
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder, ICommand command) {
        return suggestions(builder, command, () -> sender(ctx.getSource()));
    }

    /**
     * The suggestions of a legacy command for the text typed after its name, from its own {@code addTabCompletionOptions} (or its usage
     * lines), asked as {@code sender}. Shared by the server commands and the client-only ones ({@code ClientCommandHandler}).
     */
    public static java.util.concurrent.CompletableFuture<com.mojang.brigadier.suggestion.Suggestions> suggestions(
            com.mojang.brigadier.suggestion.SuggestionsBuilder builder, ICommand command, java.util.function.Supplier<ICommandSender> senderOf) {
        String remaining = builder.getRemaining();
        String[] args = remaining.split(" ", -1);
        var sub = builder.createOffset(builder.getStart() + remaining.lastIndexOf(' ') + 1);
        try {
            ICommandSender sender = senderOf.get();
            if (sender == null) return sub.buildFuture();
            var lock = org.kylebeep.legacyconnector.core.LegacyModLocks.of(command);
            List<?> completions;
            lock.lock();
            try {
                completions = command.addTabCompletionOptions(sender, args);
                // the command offers none (many 1.7.10 commands): complete from the usage lines of its own help text
                if (completions == null || completions.isEmpty()) {
                    // ... and from the words its code compares the typed ones with (many usage texts name none of them)
                    Set<String> words = new java.util.LinkedHashSet<>(UsageCompletion1710.complete(command, sender, args));
                    words.addAll(UsageCompletion1710.words(command.getClass(), "processCommand", args));
                    completions = List.copyOf(words);
                }
            } finally {
                lock.unlock();
            }
            // most commands filter by the typed prefix themselves (getListOfStringsMatchingLastWord); some return every option
            org.kylebeep.legacyconnector.core.LegacyCompletions.fitting(completions, args, () -> {
                var own = org.kylebeep.legacyconnector.core.LegacyModLocks.of(command);
                own.lock();
                try {
                    return command.addTabCompletionOptions(sender, new String[] {""});
                } finally {
                    own.unlock();
                }
            }, sender.getCommandSenderName()).forEach(sub::suggest);
        } catch (RuntimeException | LinkageError e) {
            if (REPORTED.add("tab:" + command.getCommandName()))
                LoggerFactory.getLogger("LegacyConnector/Commands").debug("Tab completion of legacy command /{} failed", command.getCommandName(), e);
        }
        return sub.buildFuture();
    }

    /** Players whose command tree is resent on the next tick, and players being resent right now (no second retry). */
    private static final Set<UUID> RESEND = ConcurrentHashMap.newKeySet();
    private static final Set<UUID> RESENDING = ConcurrentHashMap.newKeySet();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /**
     * 1.7.10 asked a command for permission only when a player typed it; 1.21 asks every command while it sends a
     * joining player the command tree, before that player is in the player list. Checks that look the sender up by
     * name there (WarpTheory) threw and the join failed with "Invalid player data". A failing check hides the command
     * and the player's tree is resent once on the next tick, when the player is listed.
     */
    private static boolean canUse(CommandSourceStack src, ICommand command) {
        try {
            if (org.kylebeep.legacyconnector.core.permission.SourceRights.lessThanPlayer(src)) return command.canCommandSenderUseCommand(new SourceSender(src));
            // a permission mod (LuckPerms, FTB Ranks) decides for real players; without one the node's default is this same legacy check
            if (src.getEntity() instanceof ServerPlayer player) {
                Boolean native_ = org.kylebeep.legacyconnector.core.permission.NativePermissions.query(player, nodeOf(command));
                if (native_ != null) return native_;
            }
            return command.canCommandSenderUseCommand(sender(src));
        } catch (RuntimeException | LinkageError e) {
            if (REPORTED.add(command.getCommandName()))
                LoggerFactory.getLogger("LegacyConnector/Commands").warn("Permission check of legacy command /{} failed; hiding it for now",
                        command.getCommandName(), e);
            if (src.getEntity() instanceof ServerPlayer player && !RESENDING.contains(player.getUUID()) && RESEND.add(player.getUUID())) {
                var server = src.getServer();
                // tell() always queues (execute() would run it now, still inside placeNewPlayer)
                server.tell(new TickTask(server.getTickCount(), () -> {
                    UUID id = player.getUUID();
                    RESEND.remove(id);
                    if (server.getPlayerList().getPlayer(id) != player) return;
                    RESENDING.add(id);
                    try {
                        server.getCommands().sendCommands(player);
                    } finally {
                        RESENDING.remove(id);
                    }
                }));
            }
            return false;
        }
    }

    /**
     * The command manager's executeCommand for a mod's command, with the very sender the caller gave. What the command or a listener of its event throws
     * is told to the sender ({@link #failure}) and ends here, as in 1.7.10.
     *
     * @param server null for a handler without one
     * @return how often the command succeeded; 0 from another thread, where the server's runs it later (its errors are told then)
     */
    public static int execute(net.minecraft.server.MinecraftServer server, ICommandSender sender, ICommand command, String[] args,
            java.util.function.Consumer<Component> tell) {
        if (server != null && !server.isSameThread()) {
            server.execute(() -> execute(server, sender, command, args, tell));
            return 0;
        }
        try {
            var event = new legacyconnector.v1_7_10.net.minecraftforge.event.CommandEvent(command, sender, args);
            if (legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event)) {
                if (event.exception == null) return 1;
                tell.accept(failure(command, event.exception));
                return 0;
            }
            var player = sender instanceof EntityPlayer p && p.mcc$entity() instanceof ServerPlayer real ? real : null;
            return run(command, sender, args, tell, player == null ? null
                    : org.kylebeep.legacyconnector.core.worldgen.LegacySearches.asker(player.createCommandSourceStack()));
        } catch (Throwable e) {
            tell.accept(failure(command, e));
            return 0;
        } finally {
            org.kylebeep.legacyconnector.core.CommandAnswers.recheck(server);
        }
    }

    /** What 1.7.10 told the sender of a command that failed (CommandHandler.executeCommand); other than a command's own error it is logged. */
    public static Component failure(ICommand command, Throwable e) {
        if (e instanceof CommandException own) return errorText(own);
        LoggerFactory.getLogger("LegacyConnector/Commands").error("Legacy command /{} failed", command.getCommandName(), e);
        return Component.translatable("commands.generic.exception");
    }

    static int run(CommandContext<CommandSourceStack> ctx, ICommand command, String[] typed) throws CommandSyntaxException {
        var source = ctx.getSource();
        try {
            return run(command, sender(source), typed, source::sendFailure, org.kylebeep.legacyconnector.core.worldgen.LegacySearches.asker(source));
        } catch (RuntimeException | LinkageError e) {
            throw org.kylebeep.legacyconnector.core.commands.FailedCommands.of(source, ctx.getInput(), failure(command, e));
        } finally {
            org.kylebeep.legacyconnector.core.CommandAnswers.recheck(source.getServer());
        }
    }

    private static int run(ICommand command, ICommandSender sender, String[] typed, java.util.function.Consumer<Component> tell,
            net.minecraft.world.entity.player.Player asker) {
        String[] args = dimensionIds(typed);
        int[] done = {0};
        // like its world generators' state, a mod's commands ran on the server thread (CustomOreGen reloads its options)
        var lock = org.kylebeep.legacyconnector.core.LegacyModLocks.of(command);
        lock.lock();
        try {
            // a command is one explicit action: its reads load chunks as in 1.7.10 (a /tp-like command reads the far surface)
            // (an operator's as many as it wants, another player's within what packets may)
            if (asker == null) legacyconnector.v1_7_10.net.minecraft.world.World.mcc$loadingReads(() -> done[0] = process(command, sender, args, tell));
            else legacyconnector.v1_7_10.net.minecraft.world.World.mcc$request(asker, () -> done[0] = process(command, sender, args, tell));
        } finally {
            lock.unlock();
        }
        return done[0];
    }

    /**
     * 1.7.10's command handler: where the command takes a player's name, a selector for several players runs it once for each, with the name in the
     * selector's place; a command error of one is told and the next one's turn comes. Any other error ends it.
     *
     * @return how often it succeeded; when it did not once, the last error is thrown
     */
    static int process(ICommand command, ICommandSender sender, String[] args, java.util.function.Consumer<Component> tell) {
        org.kylebeep.legacyconnector.core.degraded.Gaps.trigger(org.kylebeep.legacyconnector.core.degraded.Gaps.Trigger.COMMAND, command.getClass(), org.kylebeep.legacyconnector.core.degraded.Gaps.label(command.getClass()));
        int target = usernameIndex(command, args);
        if (target < 0) {
            command.processCommand(sender, args);
            return 1;
        }
        var players = legacyconnector.v1_7_10.net.minecraft.command.PlayerSelector.matchPlayers(sender, args[target]);
        if (players == null) return 0;
        List<String> names = new java.util.ArrayList<>();
        for (var player : players) names.add(player.getCommandSenderName());
        return each(command, sender, args, target, names, tell);
    }

    /** {@link #process} for the players with these names. */
    static int each(ICommand command, ICommandSender sender, String[] args, int target, List<String> names, java.util.function.Consumer<Component> tell) {
        String selector = args[target];
        int done = 0;
        CommandException last = null;
        for (String name : names) {
            args[target] = name;
            try {
                command.processCommand(sender, args);
                done++;
            } catch (CommandException e) {
                if (last != null) tell.accept(errorText(last));
                last = e;
            } catch (Throwable e) { // the ones that succeeded before it count
                if (last != null) tell.accept(errorText(last));
                if (done == 0) throw e;
                tell.accept(failure(command, e));
                return done;
            }
        }
        args[target] = selector;
        if (last == null) return done;
        if (done == 0) throw last;
        tell.accept(errorText(last));
        return done;
    }

    /** 1.7.10's CommandHandler.getUsernameIndex: the first argument the command takes a name at that holds a selector for several players, or -1. */
    public static int usernameIndex(ICommand command, String[] args) {
        for (int i = 0; i < args.length; i++) {
            if (command.isUsernameIndex(args, i) && legacyconnector.v1_7_10.net.minecraft.command.PlayerSelector.matchesMultiplePlayers(args[i])) return i;
        }
        return -1;
    }

    /**
     * The arguments with every legacy mod dimension's level key ({@code lotr:middle_earth}, or {@code legacyconnector:dim/100}) replaced
     * by its legacy id (the vanilla ones too): commands that read a dimension number ({@code parseInt}) take its name too (docs/wiki/Name-Mappings.md).
     */
    static String[] dimensionIds(String[] args) {
        String[] out = args;
        for (int i = 0; i < args.length; i++) {
            if (args[i].indexOf(':') <= 0) continue;
            var location = net.minecraft.resources.ResourceLocation.tryParse(args[i].toLowerCase(java.util.Locale.ROOT));
            Integer id = location == null ? null : switch (location.toString()) {
                case "minecraft:overworld" -> Integer.valueOf(0);
                case "minecraft:the_nether" -> Integer.valueOf(-1);
                case "minecraft:the_end" -> Integer.valueOf(1); // boxed: the switch stays Integer, a null from idOf is no unboxing
                default -> org.kylebeep.legacyconnector.v1_7_10.dimension.LegacyDimensions.idOf(location);
            };
            if (id == null) continue;
            if (out == args) out = args.clone();
            out[i] = Integer.toString(id);
        }
        return out;
    }

    static ICommandSender sender(CommandSourceStack source) {
        if (source.getEntity() != null) {
            var view = EntityBridge.wrap(source.getEntity());
            if (view instanceof ICommandSender s) return s;
        }
        // the console; a command block or a function has less
        if (source.hasPermission(4)) return MinecraftServer.mcc$wrap(source.getServer());
        return new SourceSender(source);
    }

    /** A command block, a function or another source without an entity: permission questions are answered with the level the source has. */
    private record SourceSender(CommandSourceStack source) implements ICommandSender, org.kylebeep.legacyconnector.core.commands.GamesSender {
        @Override
        public String getCommandSenderName() {
            return source.getTextName();
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.IChatComponent getFormattedCommandSenderName() {
            return new legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText(getCommandSenderName());
        }

        @Override
        public void addChatMessage(legacyconnector.v1_7_10.net.minecraft.util.IChatComponent message) {
            if (message != null) source.sendSystemMessage(message.mcc$toModern());
        }

        @Override
        public boolean canCommandSenderUseCommand(int permissionLevel, String command) {
            return source.hasPermission(permissionLevel);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates getPlayerCoordinates() {
            var at = net.minecraft.core.BlockPos.containing(source.getPosition());
            return new legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates(at.getX(), at.getY(), at.getZ());
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.world.World getEntityWorld() {
            return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(source.getLevel());
        }
    }

    static boolean isPlayer(ICommandSender sender) {
        return sender instanceof EntityPlayer;
    }
}
