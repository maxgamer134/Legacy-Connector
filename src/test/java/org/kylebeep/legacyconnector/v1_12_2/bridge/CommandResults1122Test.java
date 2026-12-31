package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.command.CommandBase;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.CommandHandler;
import legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.command.WrongUsageException;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's CommandHandler.executeCommand, called by a mod: Forge's event, a selector that names several entities, what the sender is told and the count. */
class CommandResults1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Sender implements ICommandSender {
        final List<String> told = new ArrayList<>();
        final Map<CommandResultStats.Type, Integer> stats = new EnumMap<>(CommandResultStats.Type.class);

        @Override public String getName() { return "tester"; }
        @Override public void sendMessage(ITextComponent text) { told.add(text.getUnformattedText()); }
        @Override public boolean canUseCommand(int level, String command) { return true; }
        @Override public World getEntityWorld() { return null; }
        @Override public MinecraftServer getServer() { return null; }
        @Override public void setCommandStat(CommandResultStats.Type type, int amount) { stats.put(type, amount); }
    }

    /** Greets the one its first word names. */
    private static final class Greet extends CommandBase {
        final List<String> greeted = new ArrayList<>();

        @Override public String getName() { return "greet"; }
        @Override public String getUsage(ICommandSender sender) { return "/greet <who>"; }
        @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return true; }
        @Override public boolean isUsernameIndex(String[] args, int index) { return index == 0; }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            if (args.length == 0) throw new WrongUsageException("/greet <who>");
            if (args[0].equals("nobody")) throw new CommandException("not here");
            if (args[0].equals("crash")) throw new IllegalStateException("broken");
            if (args[0].equals("missing")) throw new NoClassDefFoundError("gone");
            greeted.add(args[0]);
        }
    }

    /** What a mod's listener does with the event. */
    public static final class Listener {
        private final Consumer<CommandEvent> does;

        Listener(Consumer<CommandEvent> does) {
            this.does = does;
        }

        @SubscribeEvent
        public void onCommand(CommandEvent event) {
            does.accept(event);
        }
    }

    private final Sender sender = new Sender();
    private final Greet greet = new Greet();
    private List<String> selected = List.of();
    private final CommandHandler handler = new CommandHandler() {
        // the entities a selector names, by id (there is no server here to ask)
        @Override
        public List<String> mcc$selected(ICommandSender who, String selector) {
            return selected;
        }
    };
    private Listener listener;

    @BeforeEach
    void register() {
        handler.registerCommand(greet);
    }

    @AfterEach
    void forget() {
        if (listener != null) MinecraftForge.EVENT_BUS.unregister(listener);
    }

    private void listen(Consumer<CommandEvent> does) {
        MinecraftForge.EVENT_BUS.register(listener = new Listener(does));
    }

    @Test
    void aCommandThatRanAnswersOne() {
        assertEquals(1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of("Ann"), greet.greeted);
        assertEquals(1, sender.stats.get(CommandResultStats.Type.AFFECTED_ENTITIES));
        assertEquals(1, sender.stats.get(CommandResultStats.Type.SUCCESS_COUNT));
        assertEquals(List.of(), sender.told);
    }

    @Test
    void aFailedOneAnswersNoneAndTellsWhy() {
        for (String line : List.of("/greet", "/greet nobody", "/greet crash", "/greet missing", "/nothing")) assertEquals(0, handler.executeCommand(sender, line), line);
        assertEquals(5, sender.told.size(), "one message each: " + sender.told);
        assertEquals(0, sender.stats.get(CommandResultStats.Type.SUCCESS_COUNT));
    }

    @Test
    void aListenerStopsTheCommand() {
        listen(e -> e.setCanceled(true));
        assertEquals(1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of(), greet.greeted);
        assertEquals(List.of(), sender.told);
    }

    @Test
    void aListenersErrorReachesTheCaller() {
        listen(e -> {
            e.setException(new IllegalArgumentException("no"));
            e.setCanceled(true);
        });
        assertThrows(IllegalArgumentException.class, () -> handler.executeCommand(sender, "/greet Ann"));
        MinecraftForge.EVENT_BUS.unregister(listener);
        listen(e -> {
            e.setException(new CommandException("no"));
            e.setCanceled(true);
        });
        assertEquals(1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of(), greet.greeted);
    }

    @Test
    void aListenerChangesTheWords() {
        listen(e -> e.setParameters(new String[] {"Bob"}));
        assertEquals(1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of("Bob"), greet.greeted);
        MinecraftForge.EVENT_BUS.unregister(listener);
        listen(e -> e.setParameters(null));
        handler.executeCommand(sender, "/greet Ann");
        assertEquals(List.of("Bob", "Ann"), greet.greeted, "none given: the typed ones");
    }

    @Test
    void aSelectorForSeveralRunsTheCommandForEach() {
        selected = List.of("id-1", "nobody", "id-3");
        assertEquals(2, handler.executeCommand(sender, "/greet @a"));
        assertEquals(List.of("id-1", "id-3"), greet.greeted);
        assertEquals(1, sender.told.size());
        assertEquals(3, sender.stats.get(CommandResultStats.Type.AFFECTED_ENTITIES));
        assertEquals(2, sender.stats.get(CommandResultStats.Type.SUCCESS_COUNT));
    }

    @Test
    void aSelectorForNobodyIsAnError() {
        assertEquals(0, handler.executeCommand(sender, "/greet @a"));
        assertEquals(List.of(), greet.greeted);
        assertEquals(1, sender.told.size());
        assertEquals(0, sender.stats.get(CommandResultStats.Type.AFFECTED_ENTITIES));
        assertEquals(0, sender.stats.get(CommandResultStats.Type.SUCCESS_COUNT));
    }
}
