package org.kylebeep.legacyconnector.core.commands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.GameRules.ValueType;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.GameRuleChangeEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.commands.GameRuleCommand;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.CommandEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.WorldNotes;

/** The game's /gamerule reaches the rules old mods add, and a command a mod's listener stops counts as run. */
class OldGameRulesTest {
    /** A server with its commands, the rules of a world and no more. */
    private static final class Rules extends DedicatedServer {
        GameRules rules;
        ServerLevel level;
        Commands commands;

        private Rules() {
            super(null, null, null, null, null, null, null, null);
        }

        @Override
        public GameRules getGameRules() {
            return rules;
        }

        @Override
        public Commands getCommands() {
            return commands;
        }

        @Override
        public net.minecraft.util.profiling.ProfilerFiller getProfiler() {
            return net.minecraft.util.profiling.InactiveProfiler.INSTANCE;
        }
    }

    public static final class Listener {
        final List<String> heard = new ArrayList<>();

        @SubscribeEvent
        public void changed(GameRuleChangeEvent event) {
            heard.add(event.getRuleName() + "=" + event.getRules().getString(event.getRuleName()));
        }
    }

    private final Listener listener = new Listener();
    private final List<String> said = new ArrayList<>();
    private Rules server;
    private CommandDispatcher<CommandSourceStack> dispatcher;
    private legacyconnector.v1_12_2.net.minecraft.world.GameRules rules1122;
    private legacyconnector.v1_7_10.net.minecraft.world.GameRules rules1710;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void start() throws Exception {
        server = Allocated.of(Rules.class);
        server.rules = new GameRules();
        server.level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        server.commands = Allocated.of(Commands.class);
        dispatcher = new CommandDispatcher<>();
        Allocated.set(server.commands, Commands.class, "dispatcher", dispatcher);
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "serverThread", Thread.currentThread());
        Allocated.set(server, net.minecraft.server.MinecraftServer.class, "levels", new java.util.LinkedHashMap<>(Map.of(net.minecraft.world.level.Level.OVERWORLD, server.level)));
        OldGameRules.add("1.12.2", new legacyconnector.v1_12_2.net.minecraft.command.CommandGameRule.Mcc$Table());
        OldGameRules.add("1.7.10", new legacyconnector.v1_7_10.net.minecraft.command.CommandGameRule.Mcc$Table());
        GameRuleCommand.register(dispatcher);
        OldGameRules.register(dispatcher);
        rules1122 = legacyconnector.v1_12_2.net.minecraft.world.GameRules.mcc$of(server.rules, server);
        rules1710 = legacyconnector.v1_7_10.net.minecraft.world.GameRules.mcc$of(server.level);
        MinecraftForge.EVENT_BUS.register(listener);
    }

    @AfterEach
    void stop() {
        MinecraftForge.EVENT_BUS.unregister(listener);
        WorldNotes.clear();
    }

    private CommandSourceStack source() {
        return NativeCommands.source(server, server.level, Vec3.ZERO, null, 4, "tester", true, false, message -> said.add(message.getString()));
    }

    private int run(String line) throws CommandSyntaxException {
        return dispatcher.execute(line, source());
    }

    @Test
    void aRuleOfA1122Mod() throws Exception {
        rules1122.addGameRule("their:count", "5", ValueType.NUMERICAL_VALUE);
        assertEquals(5, run("gamerule their:count"));
        assertEquals(7, run("gamerule their:count 7"));
        assertEquals(7, rules1122.getInt("their:count"));
        assertEquals(List.of("their:count=7"), listener.heard);
        assertEquals(2, said.size());
        assertTrue(said.get(1).contains("their:count") && said.get(1).contains("7"), said.toString());
    }

    @Test
    void aRuleThatIsTrueOrFalse() throws Exception {
        rules1122.addGameRule("theirSwitch", "true", ValueType.BOOLEAN_VALUE);
        assertThrows(CommandSyntaxException.class, () -> run("gamerule theirSwitch maybe"));
        assertTrue(rules1122.getBoolean("theirSwitch"));
        run("gamerule theirSwitch false");
        assertFalse(rules1122.getBoolean("theirSwitch"));
    }

    @Test
    void aRuleOfA1710Mod() throws Exception {
        rules1710.addGameRule("anOldRule", "true");
        assertEquals(1, run("gamerule anOldRule"));
        run("gamerule anOldRule false");
        assertEquals("false", rules1710.getGameRuleStringValue("anOldRule"));
    }

    @Test
    void aNameNobodyKnowsIsTheGamesError() {
        var error = assertThrows(CommandSyntaxException.class, () -> run("gamerule nobodysRule true"));
        assertEquals(CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument(), error.getType());
        assertEquals("gamerule ".length(), error.getCursor());
        assertFalse(rules1122.hasRule("nobodysRule"));
    }

    /** 1.12.2's command set whatever name it was given. */
    @Test
    void aModOf1122MakesItsRuleByCommand() {
        assertEquals(1, OldGameRules.adding("1.12.2", () -> {
            try {
                run("gamerule madeByCommand 3");
                return 1;
            } catch (CommandSyntaxException e) {
                throw new AssertionError(e);
            }
        }));
        assertEquals("3", rules1122.getString("madeByCommand"));
        assertEquals(List.of("madeByCommand=3"), listener.heard);
    }

    @Test
    void theGamesRulesStayTheGames() throws Exception {
        run("gamerule keepInventory true");
        assertTrue(server.rules.getBoolean(GameRules.RULE_KEEPINVENTORY));
        assertThrows(CommandSyntaxException.class, () -> run("gamerule keepInventory maybe"));
    }

    private List<String> offered(String line) throws Exception {
        return dispatcher.getCompletionSuggestions(dispatcher.parse(line, source())).get().getList().stream().map(Suggestion::getText).toList();
    }

    @Test
    void whatIsOffered() throws Exception {
        rules1122.addGameRule("theirSwitch", "true", ValueType.BOOLEAN_VALUE);
        assertEquals(List.of("theirSwitch"), offered("gamerule their"));
        assertEquals(List.of("true"), offered("gamerule theirSwitch t"));
        assertEquals(List.of("keepInventory"), offered("gamerule keepI"), "once, by the game");
    }

    @Test
    void aStoppedCommandCountsAsRun() throws Exception {
        assertEquals(1, NativeCommands.run(source(), "gamerule keepInventory true"));
        assertEquals(0, NativeCommands.run(source(), "gamerule nobodysRule true"));
        java.util.function.Consumer<CommandEvent> stop = e -> {
            e.setCanceled(true);
            NativeCommands.stopped();
        };
        try (var events = new org.kylebeep.legacyconnector.GameEvents().on(CommandEvent.class, stop)) {
            assertEquals(1, NativeCommands.run(source(), "gamerule nobodysRule true"));
        }
        assertEquals(0, NativeCommands.run(source(), "gamerule nobodysRule true"), "only that one");
    }
}
