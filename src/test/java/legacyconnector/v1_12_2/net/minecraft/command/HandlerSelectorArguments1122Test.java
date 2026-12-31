package legacyconnector.v1_12_2.net.minecraft.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * 1.12.2's {@code CommandHandler.executeCommand} asks {@code isUsernameIndex}: at such an index a selector for several players runs the command
 * once per match. With no match it does not run at all: the sender is told "commands.generic.selector.notFound" and the result is 0.
 */
class HandlerSelectorArguments1122Test {
    @Test
    void aSelectorThatMatchesNobodyRunsNothing() {
        GameForTests.boot();
        var runs = new ArrayList<String>();
        var told = new ArrayList<ITextComponent>();
        var handler = new CommandHandler() {
            @Override
            public MinecraftServer getServer() {
                return new MinecraftServer();
            }
        };
        handler.registerCommand(new CommandBase() {
            @Override
            public String getName() {
                return "gift";
            }

            @Override
            public String getUsage(ICommandSender sender) {
                return "/gift <player>";
            }

            @Override
            public boolean isUsernameIndex(String[] args, int index) {
                return index == 0;
            }

            @Override
            public void execute(MinecraftServer server, ICommandSender sender, String[] args) {
                runs.add(args[0]);
            }
        });
        ICommandSender sender = new ICommandSender() {
            @Override
            public String getName() {
                return "Console";
            }

            @Override
            public boolean canUseCommand(int permLevel, String commandName) {
                return true;
            }

            @Override
            public void sendMessage(ITextComponent component) {
                told.add(component);
            }

            @Override
            public BlockPos getPosition() {
                return BlockPos.ORIGIN;
            }

            @Override
            public World getEntityWorld() {
                return null;
            }

            @Override
            public MinecraftServer getServer() {
                return null;
            }
        };

        int result = handler.executeCommand(sender, "/gift @a");

        assertEquals(List.of(), runs, "the selector is expanded before the command runs, never handed to it");
        assertEquals(0, result);
        assertEquals(1, told.size());
        var message = assertInstanceOf(TextComponentTranslation.class, told.get(0));
        assertEquals("commands.generic.selector.notFound", message.getKey());
    }
}
