package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.List;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.FunctionInstantiationException;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.TraceCallbacks;
import net.minecraft.commands.functions.InstantiatedFunction;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.ServerFunctionManager;

/**
 * 1.20.1 command-function calls whose signatures changed in 1.21.1.
 */
public final class CommandFunctionCompat {
    private CommandFunctionCompat() {}

    /**
     * 1.20.1 accepted a concrete CommandSourceStack; 1.21.1's generic
     * CommandFunction.fromLines erases its source parameter to ExecutionCommandSource.
     * The type bound is satisfied by CommandSourceStack, so keep the old call surface.
     */
    public static CommandFunction<CommandSourceStack> fromLines(
            ResourceLocation id,
            CommandDispatcher<CommandSourceStack> dispatcher,
            CommandSourceStack source,
            List<String> lines) {
        return CommandFunction.fromLines(id, dispatcher, source, lines);
    }

    /**
     * {@code ServerFunctionManager.execute(function, source)} (1.20.1 ran the function at once and answered the number of entries its run executed;
     * 1.21.1 runs it at once and answers nothing): the function runs as 1.21.1 runs it, and a tracer counts what 1.20.1 counted: every command, and
     * for every function a command calls (once per source an {@code execute} forks to) one entry for the call plus that function's commands, all the
     * way down. Recursion needs no guard of its own: the run stops at the game's command chain limit, and the answer is capped at that limit, where
     * 1.20.1's loop returned.
     * Called while a function is already running, 1.20.1 queued the call behind it and answered 0; so does this (the call runs after the current
     * command, in the same run). A function that cannot be instantiated runs nothing and answers 0.
     */
    public static int executeForResult(
            ServerFunctionManager manager,
            CommandFunction<CommandSourceStack> function,
            CommandSourceStack source) {
        if (running()) {
            manager.execute(function, source);
            return 0;
        }
        InstantiatedFunction<CommandSourceStack> instance;
        try {
            instance = function.instantiate(null, manager.getDispatcher());
        } catch (FunctionInstantiationException e) {
            manager.execute(function, source); // logs the failure as 1.21.1 does
            return 0;
        }
        Count count = new Count(chainLimit(source));
        Commands.executeCommandInContext(source, context -> queue(context, instance, source, count));
        return count.result();
    }

    /** Queues the function's run on {@code context} with {@code count} as its tracer (the run itself is the context's). */
    static void queue(ExecutionContext<CommandSourceStack> context, InstantiatedFunction<CommandSourceStack> instance, CommandSourceStack source, Count count) {
        context.tracer(count);
        ExecutionContext.queueInitialFunctionCall(context, instance, source, CommandResultCallback.EMPTY);
    }

    /** 1.20.1's entry count: each command, and each call of a function from a command (the top-level call, at depth 0, was no entry). */
    static final class Count implements TraceCallbacks {
        private final int limit;
        int entries;

        Count(int limit) {
            this.limit = limit;
        }

        /** The count, at most the chain limit (1.20.1 returned when its count reached it). */
        int result() {
            return Math.min(entries, limit);
        }

        @Override
        public void onCommand(int depth, String command) {
            entries++;
        }

        @Override
        public void onCall(int depth, ResourceLocation function, int size) {
            if (depth > 0) entries++;
        }

        @Override
        public void onReturn(int depth, String command, int result) {
        }

        @Override
        public void onError(String message) {
        }

        @Override
        public void close() {
        }
    }

    /** The command chain limit of the source's server, as 1.21.1's run reads it (65536, the rule's default, without a server). */
    static int chainLimit(CommandSourceStack source) {
        net.minecraft.server.MinecraftServer server = source.getServer();
        return server == null ? 65536 : Math.max(1, server.getGameRules().getInt(net.minecraft.world.level.GameRules.RULE_MAX_COMMAND_CHAIN_LENGTH));
    }

    private static volatile java.lang.reflect.Field currentContext;

    /** A function run is in progress on this thread (1.21.1's {@code Commands.CURRENT_EXECUTION_CONTEXT}). */
    static boolean running() {
        try {
            return context().get() != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    private static ThreadLocal<Object> context() throws ReflectiveOperationException {
        java.lang.reflect.Field f = currentContext;
        if (f == null) {
            f = Commands.class.getDeclaredField("CURRENT_EXECUTION_CONTEXT");
            f.setAccessible(true);
            currentContext = f;
        }
        return (ThreadLocal<Object>) f.get(null);
    }

    /**
     * 1.20.1 executed functions synchronously and returned a command count.
     * 1.21.1 queues the work and returns void. Legacy callers that use the old
     * integer result are not rewritten; the transformer only selects this helper
     * when that result is immediately discarded.
     */
    public static void execute(
            ServerFunctionManager manager,
            CommandFunction<CommandSourceStack> function,
            CommandSourceStack source) {
        manager.execute(function, source);
    }

    /** {@code new CommandFunction(id, entries)}: each entry is one action of the function; the queue of further steps is the game's own now. */
    public static CommandFunction<CommandSourceStack> function(ResourceLocation id, FunctionEntry1201[] entries) {
        List<net.minecraft.commands.execution.UnboundEntryAction<CommandSourceStack>> actions = new java.util.ArrayList<>();
        for (FunctionEntry1201 entry : entries) {
            actions.add((source, context, frame) -> entry.execute(source.getServer().getFunctions(), source, new java.util.ArrayDeque<>(), context.forkLimit(), frame.depth(), null));
        }
        return new net.minecraft.commands.functions.PlainTextFunction<>(id, actions);
    }
}
