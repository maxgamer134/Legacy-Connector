package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.command.CommandBase;
import legacyconnector.v1_7_10.net.minecraft.command.CommandHandler;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.command.WrongUsageException;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10's CommandHandler: a failed command answers 0 and tells the sender why, and a line of several words is completed by the command itself. */
class CommandResults1710Test {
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

    private static final class Sum extends CommandBase {
        ICommandSender ranFor;
        int sum;

        @Override public String getCommandName() { return "sum"; }
        @Override public String getCommandUsage(ICommandSender sender) { return "/sum <a> <b>"; }
        @Override public List getCommandAliases() { return List.of("add", "sub"); }

        @Override
        public void processCommand(ICommandSender sender, String[] args) {
            ranFor = sender;
            if (args.length != 2) throw new WrongUsageException("/sum <a> <b>");
            if (args[0].equals("crash")) throw new IllegalStateException("broken");
            sum = parseInt(sender, args[0]) + parseInt(sender, args[1]);
        }

        @Override
        public List addTabCompletionOptions(ICommandSender sender, String[] args) {
            return getListOfStringsMatchingLastWord(args, "one", "two" + args.length);
        }
    }

    private static class Sub extends CommandBase {
        @Override public String getCommandName() { return "sub"; }
        @Override public String getCommandUsage(ICommandSender sender) { return "/sub"; }
        @Override public void processCommand(ICommandSender sender, String[] args) {}
    }

    private final Sender sender = new Sender();
    private final Sum sum = new Sum();
    private final CommandHandler handler = new CommandHandler();

    CommandResults1710Test() {
        handler.registerCommand(new Sub());
        handler.registerCommand(sum);
    }

    @Test
    void aCommandThatRanAnswersOne() {
        assertEquals(1, handler.executeCommand(sender, "/sum 20 22"));
        assertEquals(42, sum.sum);
        assertEquals(1, handler.executeCommand(sender, " add 1 2"));
        assertEquals(3, sum.sum);
        assertSame(sender, sum.ranFor, "the caller's own sender");
        assertEquals(List.of(), sender.told);
    }

    @Test
    void aFailedOneAnswersNoneAndTellsWhy() {
        assertEquals(0, handler.executeCommand(sender, "/sum x 1"));
        assertEquals(0, handler.executeCommand(sender, "/sum"));
        assertEquals(0, handler.executeCommand(sender, "/sum crash 1"));
        assertEquals(3, sender.told.size(), "one message each: " + sender.told);
        assertEquals(0, handler.executeCommand(sender, "/nothing"));
        sender.allowed = false;
        assertEquals(0, handler.executeCommand(sender, "/sum 1 2"));
        assertEquals(5, sender.told.size());
        assertEquals(0, sum.sum);
    }

    @Test
    void aBrokenPermissionCheckIsToldToo() {
        var broken = new Sub() {
            @Override public boolean canCommandSenderUseCommand(ICommandSender who) { throw new IllegalStateException("no name"); }
        };
        var own = new CommandHandler();
        own.registerCommand(broken);
        assertEquals(0, own.executeCommand(sender, "/sub"));
        assertEquals(1, sender.told.size());
    }

    /** A command error of one player is told and the next one's turn comes; any other error ends it, and those before it count. */
    @Test
    void aSelectorsCommandCountsTheOnesThatSucceeded() {
        List<String> ran = new ArrayList<>(), told = new ArrayList<>();
        var greet = new Sub() {
            @Override
            public void processCommand(ICommandSender who, String[] args) {
                if (args[0].equals("away")) throw new WrongUsageException("away");
                if (args[0].equals("crash")) throw new IllegalStateException("broken");
                ran.add(args[0]);
            }
        };
        java.util.function.Consumer<net.minecraft.network.chat.Component> tell = text -> told.add(text.getString());
        assertEquals(2, CommandBridge1710.each(greet, sender, new String[] {"@a"}, 0, List.of("Ann", "away", "Bob"), tell));
        assertEquals(1, told.size());
        assertEquals(1, CommandBridge1710.each(greet, sender, new String[] {"@a"}, 0, List.of("Cid", "crash", "Dan"), tell));
        assertEquals(2, told.size());
        assertEquals(List.of("Ann", "Bob", "Cid"), ran);
        assertThrows(IllegalStateException.class, () -> CommandBridge1710.each(greet, sender, new String[] {"@a"}, 0, List.of("crash", "Dan"), tell));
        assertEquals(2, told.size(), "the caller tells it");
    }

    @Test
    void theCommandCompletesItsWords() {
        assertEquals(List.of("two1"), handler.getPossibleCommands(sender, "sum tw"));
        assertEquals(List.of("one", "two2"), handler.getPossibleCommands(sender, "sum a "));
        assertNull(handler.getPossibleCommands(sender, "nothing a"));
        assertEquals(List.of("sub", "sum"), handler.getPossibleCommands(sender, "SU"));
    }

    @Test
    void aNameGoesBeforeAnAlias() {
        assertEquals("sub", ((CommandBase) handler.getCommands().get("sub")).getCommandName());
        assertSame(sum, handler.getCommands().get("add"));
    }

    /** Command blocks and "execute store" ask the game's dispatcher: it counts a command as failed by the exception. */
    @Test
    void theGameCountsAFailureToo() throws Exception {
        var source = new net.minecraft.commands.CommandSourceStack(net.minecraft.commands.CommandSource.NULL, net.minecraft.world.phys.Vec3.ZERO,
                net.minecraft.world.phys.Vec2.ZERO, null, 2, "@", net.minecraft.network.chat.Component.literal("@"), null, null);
        var context = new com.mojang.brigadier.context.CommandContextBuilder<>(new com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack>(),
                source, new com.mojang.brigadier.tree.RootCommandNode<>(), 0).build("sum");
        assertEquals(1, CommandBridge1710.run(context, sum, new String[] {"1", "2"}));
        var e = assertThrows(CommandSyntaxException.class, () -> CommandBridge1710.run(context, sum, new String[] {"x", "2"}));
        assertTrue(e.getRawMessage() instanceof net.minecraft.network.chat.Component);
    }
}
