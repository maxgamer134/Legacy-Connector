package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.command.CommandException;
import legacyconnector.v1_7_10.net.minecraft.command.ICommandSender;
import legacyconnector.v1_7_10.net.minecraft.command.server.CommandTestForBlock;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentText;
import legacyconnector.v1_7_10.net.minecraft.util.ChatComponentTranslation;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.IChatComponent;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1710.OwnWorld1710;

/** 1.7.10's /testforblock, read from CommandTestForBlock.processCommand: what it says and in which order it looks. */
class TestForBlock1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private final World world = new OwnWorld1710.Building();
    private final List<String> told = new ArrayList<>();

    private final ICommandSender sender = new ICommandSender() {
        @Override
        public String getCommandSenderName() {
            return "Tester";
        }

        @Override
        public IChatComponent getFormattedCommandSenderName() {
            return new ChatComponentText("Tester");
        }

        @Override
        public void addChatMessage(IChatComponent text) {
            told.add(text instanceof ChatComponentTranslation t ? t.getKey() : text.getUnformattedText());
        }

        @Override
        public boolean canCommandSenderUseCommand(int level, String command) {
            return true;
        }

        @Override
        public ChunkCoordinates getPlayerCoordinates() {
            return new ChunkCoordinates(0, 0, 0);
        }

        @Override
        public World getEntityWorld() {
            return world;
        }
    };

    private String refused(String... words) {
        return assertThrows(CommandException.class, () -> new CommandTestForBlock().processCommand(sender, words)).getMessage();
    }

    @Test
    void itComparesTheBlockItsNumberAndItsTag() {
        world.setBlock(3, 64, 3, Blocks.wool, 4, 2);
        world.setBlock(4, 64, 3, Blocks.chest, 0, 2);
        var command = new CommandTestForBlock();
        command.processCommand(sender, new String[] {"3", "64", "3", "minecraft:wool"});
        command.processCommand(sender, new String[] {"3", "64", "3", "wool", "4"});
        command.processCommand(sender, new String[] {"3", "64", "3", "wool", "-1"});
        assertEquals(List.of("commands.testforblock.success", "commands.testforblock.success", "commands.testforblock.success"), told);
        assertEquals("commands.testforblock.failed.data", refused("3", "64", "3", "wool", "5"));
        assertEquals("commands.testforblock.failed.tile", refused("3", "64", "3", "dirt"));
        assertEquals("commands.testforblock.usage", refused("3", "64", "3"));
        assertEquals("commands.testforblock.failed.nbt", refused("4", "64", "3", "chest", "-1", "{CustomName:\"key\"}"));
        assertEquals(3, told.size());
    }
}
