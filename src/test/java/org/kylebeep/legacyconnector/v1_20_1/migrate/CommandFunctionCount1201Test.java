package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.execution.CustomCommandExecutor;
import net.minecraft.commands.execution.ExecutionContext;
import net.minecraft.commands.execution.tasks.CallFunction;
import net.minecraft.commands.functions.CommandFunction;
import net.minecraft.commands.functions.InstantiatedFunction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.20.1's {@code ServerFunctionManager.execute} answer (CommandFunctionCompat.executeForResult): the entries its run executed, counted by a tracer
 * on 1.21.1's run. A test command {@code call} queues a call of another function from inside the run, as {@code /function} does.
 */
class CommandFunctionCount1201Test {
    private static final AtomicReference<InstantiatedFunction<CommandSourceStack>> CALLED = new AtomicReference<>();
    private static CommandDispatcher<CommandSourceStack> dispatcher;
    private static CommandSourceStack source;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        dispatcher = new CommandDispatcher<>();
        dispatcher.register(Commands.literal("ping").executes(c -> 1));
        dispatcher.register(Commands.literal("call").executes((CustomCommandExecutor.CommandAdapter<CommandSourceStack>) (src, chain, modifiers, control) ->
                control.queueNext(new CallFunction<>(CALLED.get(), CommandResultCallback.EMPTY, false).bind(src))));
        source = new CommandSourceStack(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 4, "test", Component.literal("test"), null, null);
    }

    private static InstantiatedFunction<CommandSourceStack> function(String name, String... lines) throws Exception {
        return CommandFunction.fromLines(Identifier.fromNamespaceAndPath("test", name), dispatcher, source, List.of(lines)).instantiate(null, dispatcher);
    }

    private static int run(InstantiatedFunction<CommandSourceStack> function, int chainLimit) {
        CommandFunctionCompat.Count count = new CommandFunctionCompat.Count(chainLimit);
        try (ExecutionContext<CommandSourceStack> context = new ExecutionContext<>(chainLimit, 65536, InactiveProfiler.INSTANCE)) {
            CommandFunctionCompat.queue(context, function, source, count);
            context.runCommandQueue();
        }
        return count.result();
    }

    @Test
    void topLevelCommandsCountOnce() throws Exception {
        assertEquals(2, run(function("flat", "ping", "# a comment", "", "ping"), 65536));
    }

    @Test
    void aCalledFunctionCountsItsCallAndItsCommands() throws Exception {
        CALLED.set(function("inner", "ping", "ping"));
        // 1.20.1: ping, call, the called function's entry, its two pings, ping = 6
        assertEquals(6, run(function("outer", "ping", "call", "ping"), 65536));
    }

    @Test
    void recursionStopsAtTheChainLimit() throws Exception {
        CALLED.set(function("leaf", "ping"));
        InstantiatedFunction<CommandSourceStack> loop = function("loop", "ping", "call");
        CALLED.set(loop);
        int entries = run(loop, 50);
        assertEquals(50, entries, "the run ends at the chain limit and the count is capped there, as 1.20.1's loop returned");
    }
}
