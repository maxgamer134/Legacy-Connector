package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import legacyconnector.v1_12_2.net.minecraft.command.CommandBase;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.client.ClientCommandHandler;
import legacyconnector.v1_12_2.net.minecraftforge.client.IClientCommand;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.CommandEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.12.2's ClientCommandHandler.executeCommand: 1 ran, 0 none or stopped by a listener, -1 refused. */
class ClientCommandAnswers1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Sender implements ICommandSender {
        final List<String> told = new ArrayList<>();

        @Override public String getName() { return "tester"; }
        @Override public void sendMessage(ITextComponent text) { told.add(text.getUnformattedText()); }
        @Override public boolean canUseCommand(int level, String command) { return true; }
        @Override public World getEntityWorld() { return null; }
        @Override public MinecraftServer getServer() { return null; }
    }

    private static final class Greet extends CommandBase implements IClientCommand {
        final List<String> greeted = new ArrayList<>();
        boolean allowed = true;

        @Override public String getName() { return "greet"; }
        @Override public String getUsage(ICommandSender sender) { return "/greet <who>"; }
        @Override public boolean checkPermission(MinecraftServer server, ICommandSender sender) { return allowed; }
        @Override public boolean allowUsageWithoutPrefix(ICommandSender sender, String message) { return message.endsWith("!"); }

        @Override
        public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
            if (args[0].equals("nobody")) throw new CommandException("not here");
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
            if (event.getCommand() instanceof Greet) does.accept(event);
        }
    }

    private final Sender sender = new Sender();
    private final Greet greet = new Greet();
    private final ClientCommandHandler handler = new ClientCommandHandler();
    private Listener listener;

    ClientCommandAnswers1122Test() {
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
    void aFailedOneRanAndIsNotSaid() {
        assertEquals(1, handler.executeCommand(sender, "/greet nobody"));
        assertEquals(1, sender.told.size());
        assertEquals(1, handler.executeCommand(sender, "greet Ann!"));
        assertEquals(0, handler.executeCommand(sender, "greet Ann"));
        assertEquals(List.of("Ann!"), greet.greeted);
    }

    @Test
    void theCommandIsAskedFirst() {
        greet.allowed = false;
        assertEquals(-1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of(), greet.greeted);
        assertEquals(1, sender.told.size());
    }

    @Test
    void aListenerStopsIt() {
        listen(e -> e.setCanceled(true));
        assertEquals(0, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(List.of(), sender.told);
        MinecraftForge.EVENT_BUS.unregister(listener);
        listen(e -> {
            e.setException(new CommandException("no"));
            e.setCanceled(true);
        });
        assertEquals(-1, handler.executeCommand(sender, "/greet Ann"));
        assertEquals(1, sender.told.size());
        assertEquals(List.of(), greet.greeted);
    }
}
