package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.command.CommandBase;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.command.WrongUsageException;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.client.ClientCommandHandler;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.CommandEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.7.10's ClientCommandHandler.executeCommand: 1 ran, 0 none or stopped by a listener, -1 refused or failed. */
class ClientCommandAnswers1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Sender implements ICommandSender {
        final List<String> told = new ArrayList<>();
        boolean allowed = true;

        @Override public String getCommandSenderName() { return "tester"; }
        @Override public IChatComponent getFormattedCommandSenderName() { return new ChatComponentText("tester"); }
        @Override public void addChatMessage(IChatComponent message) { told.add(message.getUnformattedText()); }
        @Override public boolean canCommandSenderUseCommand(int level, String command) { return allowed; }
        @Override public ChunkCoordinates getPlayerCoordinates() { return new ChunkCoordinates(0, 64, 0); }
        @Override public World getEntityWorld() { return null; }
    }

    private static final class Greet extends CommandBase {
        final List<String> greeted = new ArrayList<>();

        @Override public String getCommandName() { return "greet"; }
        @Override public String getCommandUsage(ICommandSender sender) { return "/greet <who>"; }
        @Override public List getCommandAliases() { return List.of("hello"); }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            if (args.length == 0) throw new WrongUsageException("/greet <who>");
            if (args[0].equals("crash")) throw new IllegalStateException("broken");
            greeted.add(args[0]);
        }
    }

    public static final class Listener {
        private final Consumer<CommandEvent> does;

        Listener(Consumer<CommandEvent> does) {
            this.does = does;
        }

        @SubscribeEvent
        public void onCommand(CommandEvent event) {
            if (event.command instanceof Greet) does.accept(event);
        }
    }

    private final Sender sender = new Sender();
    private final Greet greet = new Greet();
    private final ClientCommandHandler handler = new ClientCommandHandler();
    private Listener listener;

    ClientCommandAnswers1710Test() {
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
    void itsAliasRunsItToo() {
        assertEquals(1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(1, handler.executeCommand(sender, "/hello Bob"));
        assertEquals(List.of("Ann", "Bob"), greet.greeted);
        assertEquals(0, handler.executeCommand(sender, "/nothing"));
        assertEquals(List.of(), sender.told);
    }

    @Test
    void aFailedOneIsToldAndNotSaid() {
        assertEquals(-1, handler.executeCommand(sender, "/greet"));
        assertEquals(-1, handler.executeCommand(sender, "/greet crash"));
        assertEquals(2, sender.told.size(), "one message each: " + sender.told);
    }

    @Test
    void theCommandIsAskedFirst() {
        sender.allowed = false;
        assertEquals(-1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of(), greet.greeted);
        assertEquals(1, sender.told.size());
    }

    @Test
    void aListenerStopsIt() {
        listen(e -> e.setCanceled(true));
        assertEquals(0, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of(), greet.greeted);
        assertEquals(List.of(), sender.told);
        MinecraftForge.EVENT_BUS.unregister(listener);
        listen(e -> {
            e.exception = new IllegalArgumentException("no");
            e.setCanceled(true);
        });
        assertEquals(-1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(1, sender.told.size());
    }
}
