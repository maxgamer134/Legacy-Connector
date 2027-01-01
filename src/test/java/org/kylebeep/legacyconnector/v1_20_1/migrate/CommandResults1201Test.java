package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandResultCallback;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.CommandEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameEvents;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.20.1's answers of {@code Commands.performPrefixedCommand} and {@code performCommand}, from the game's own run of the command. */
class CommandResults1201Test {
    private static final class OwnSource extends CommandSourceStack {
        OwnSource(MinecraftServer server) {
            super(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, 4, "test", Component.literal("test"), server, null);
        }
    }

    private final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();
    private final List<String> order = new ArrayList<>();
    private Commands commands;
    private CommandSourceStack source;
    private GameEvents events;

    @BeforeEach
    void server() throws Exception {
        GameForTests.boot();
        var server = Allocated.of(DedicatedServer.class);
        var rules = new GameRules();
        Allocated.set(server, MinecraftServer.class, "profiler", InactiveProfiler.INSTANCE);
        var level = Allocated.of(ServerLevel.class); // the server asks its overworld for the game rules
        Allocated.set(level, Level.class, "levelData", java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {WritableLevelData.class},
                (p, m, a) -> m.getName().equals("getGameRules") ? rules : null));
        Allocated.set(server, MinecraftServer.class, "levels", java.util.Map.of(Level.OVERWORLD, level));
        commands = Allocated.of(Commands.class);
        Allocated.set(commands, Commands.class, "dispatcher", dispatcher);
        source = new OwnSource(server);
        events = new GameEvents();
        dispatcher.register(Commands.literal("twelve").executes(c -> 12));
        dispatcher.register(Commands.literal("none").executes(c -> 0));
        dispatcher.register(Commands.literal("fail").executes(c -> {
            throw new SimpleCommandExceptionType(Component.literal("no")).create();
        }));
        dispatcher.register(Commands.literal("crash").executes(c -> {
            throw new IllegalStateException("broken");
        }));
        dispatcher.register(Commands.literal("each").fork(dispatcher.getRoot(), c -> List.of(c.getSource(), c.getSource().withPermission(2), c.getSource())));
        dispatcher.register(Commands.literal("as").redirect(dispatcher.getRoot(), c -> c.getSource().withPermission(2)));
        dispatcher.register(Commands.literal("nested").executes(c -> {
            order.add("before");
            int inner = CommandResults1201.performPrefixedCommand(commands, c.getSource(), "each noted");
            order.add("after " + inner);
            return 5;
        }));
        dispatcher.register(Commands.literal("noted").executes(c -> {
            order.add("inner");
            return 40;
        }));
    }

    @AfterEach
    void close() throws Exception {
        events.close();
    }

    private int run(String line) {
        return CommandResults1201.performPrefixedCommand(commands, source, line);
    }

    @Test
    void theNumberOfTheCommandIsTheAnswer() {
        assertEquals(12, run("/twelve"));
        assertEquals(12, run("twelve"));
        assertEquals(12, run("as twelve"));
        assertEquals(0, run("none"));
        assertEquals(12, CommandResults1201.performCommand(commands, dispatcher.parse("twelve", source), "twelve"));
    }

    @Test
    void aParsedCommandRunTwiceAnswersTwiceAndKeepsItsSource() {
        var parsed = dispatcher.parse("each twelve", source);
        assertEquals(3, CommandResults1201.performCommand(commands, parsed, "each twelve"));
        assertEquals(3, CommandResults1201.performCommand(commands, parsed, "each twelve"));
        org.junit.jupiter.api.Assertions.assertSame(source, parsed.getContext().getSource());
    }

    @Test
    void aFailedOrUnknownCommandAnswersNothing() {
        assertEquals(0, run("fail"));
        assertEquals(0, run("crash"));
        assertEquals(0, run("no such command"));
        assertEquals(0, run("each fail"));
    }

    @Test
    void aForkedCommandAnswersHowManySucceeded() {
        assertEquals(3, run("each twelve"));
    }

    @Test
    void aCommandInsideACommandHasRunWhenItAnswers() {
        assertEquals(5, run("nested"));
        assertEquals(List.of("before", "inner", "inner", "inner", "after 3"), order);
    }

    @Test
    void aCancelledCommandAnswersOne() {
        events.on(CommandEvent.class, e -> {
            if (e.getParseResults().getReader().getString().equals("twelve")) e.setCanceled(true);
        });
        assertEquals(1, run("twelve"));
        assertEquals(3, run("each twelve"));
    }

    @Test
    void theSourceKeepsItsOwnListener() {
        List<Integer> heard = new ArrayList<>();
        CommandResultCallback own = (success, result) -> heard.add(result);
        source = source.withCallback(own);
        assertEquals(12, run("twelve"));
        assertEquals(List.of(12), heard);
        assertSame(own, source.callback());
    }

    /** The game's function manager without the packs behind it. */
    private static class Functions extends net.minecraft.server.ServerFunctionManager {
        static CommandDispatcher<CommandSourceStack> known;

        Functions() {
            super(null, null);
        }

        @Override
        public CommandDispatcher<CommandSourceStack> getDispatcher() {
            return known;
        }
    }

    private net.minecraft.commands.functions.CommandFunction<CommandSourceStack> function(String name, String... lines) {
        return net.minecraft.commands.functions.CommandFunction.fromLines(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("test", name), dispatcher, source, List.of(lines));
    }

    /** {@code function outer} and {@code function inner} as the game's own command queues them; {@code ask} is a mod's command that runs the line {@code inner}. */
    private void functions(String inner, java.util.Map<String, net.minecraft.commands.functions.CommandFunction<CommandSourceStack>> named) {
        var function = Commands.literal("function");
        for (String name : List.of("outer", "inner")) {
            function.then(Commands.literal(name).executes((net.minecraft.commands.execution.CustomCommandExecutor.CommandAdapter<CommandSourceStack>) (src, chain, modifiers, control) -> {
                try {
                    control.queueNext(new net.minecraft.commands.execution.tasks.CallFunction<>(named.get(name).instantiate(null, dispatcher), CommandResultCallback.EMPTY, false).bind(src));
                } catch (net.minecraft.commands.FunctionInstantiationException e) {
                    throw new IllegalStateException(e);
                }
            }));
        }
        dispatcher.register(function);
        dispatcher.register(Commands.literal("ask").executes(c -> {
            order.add("ask");
            order.add("answer " + CommandResults1201.performPrefixedCommand(commands, c.getSource(), inner));
            return 1;
        }));
        dispatcher.register(Commands.literal("last").executes(c -> {
            order.add("last");
            return 1;
        }));
    }

    /** 1.20.1's function manager took a function called while one runs behind the command at work and answered 0; any other command had run. */
    @Test
    void aFunctionInsideAFunctionComesAfterTheCommandThatAsked() {
        var named = new java.util.HashMap<String, net.minecraft.commands.functions.CommandFunction<CommandSourceStack>>();
        functions("as function inner", named);
        named.put("inner", function("inner", "noted"));
        named.put("outer", function("outer", "ask", "nested", "last"));
        run("function outer");
        assertEquals(List.of("ask", "answer 0", "inner", "before", "inner", "inner", "inner", "after 3", "last"), order);
        order.clear();
        run("ask");
        assertEquals(List.of("ask", "inner"), order.subList(0, 2), "no function is at work: it has run");
    }

    /** Also through another command that a mod's command runs in between. */
    @Test
    void aFunctionTwoCommandsDeepComesAfterTheFunctionsCommand() {
        var named = new java.util.HashMap<String, net.minecraft.commands.functions.CommandFunction<CommandSourceStack>>();
        functions("function inner", named);
        dispatcher.register(Commands.literal("deep").executes(c -> {
            CommandResults1201.performPrefixedCommand(commands, c.getSource(), "ask");
            order.add("deep");
            return 1;
        }));
        named.put("inner", function("inner", "noted"));
        named.put("outer", function("outer", "deep", "last"));
        run("function outer");
        assertEquals(List.of("ask", "answer 0", "deep", "inner", "last"), order);
    }

    /** A function that calls itself this way ended at the game's limit of commands. */
    @Test
    void aFunctionThatCallsItselfEndsAtTheLimit() {
        source.getServer().getGameRules().getRule(GameRules.RULE_MAX_COMMAND_CHAIN_LENGTH).set(2000, null);
        var named = new java.util.HashMap<String, net.minecraft.commands.functions.CommandFunction<CommandSourceStack>>();
        functions("function outer", named);
        named.put("outer", function("outer", "ask"));
        run("function outer");
        org.junit.jupiter.api.Assertions.assertTrue(order.size() > 200 && order.size() <= 4000, order.size() + " entries");
        assertEquals(List.of("answer 0"), order.stream().filter(o -> o.startsWith("answer")).distinct().toList(), "one after the other, none inside another");
    }

    /** {@code ServerFunctionManager.execute}: at once and counted from a command, behind the command at work and 0 from a function. */
    @Test
    void theManagersOwnCallKeepsTheSameOrder() throws Exception {
        var manager = Allocated.of(Functions.class);
        Allocated.set(manager, net.minecraft.server.ServerFunctionManager.class, "server", source.getServer());
        Functions.known = dispatcher;
        var inner = function("inner", "noted", "noted");
        dispatcher.register(Commands.literal("mods").executes(c -> {
            order.add("answer " + CommandFunctionCompat.executeForResult(manager, inner, c.getSource()));
            return 1;
        }));
        run("mods");
        assertEquals(List.of("inner", "inner", "answer 2"), order);
        order.clear();
        assertEquals(4, CommandFunctionCompat.executeForResult(manager, function("outer", "mods"), source), "the command, the call it asked for and its two commands");
        assertEquals(List.of("answer 0", "inner", "inner"), order);
    }
}
