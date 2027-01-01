package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.command.CommandException;
import legacyconnector.v1_12_2.net.minecraft.command.CommandResultStats;
import legacyconnector.v1_12_2.net.minecraft.command.ICommandSender;
import legacyconnector.v1_12_2.net.minecraft.command.server.CommandTestForBlock;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.server.MinecraftServer;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.text.ITextComponent;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.OwnWorld1122;

/** 1.12.2's /testforblock, read from CommandTestForBlock.execute: what it says and in which order it looks. */
class TestForBlock1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private final World world = new OwnWorld1122.Building();
    private final List<String> told = new ArrayList<>();

    private final ICommandSender sender = new ICommandSender() {
        @Override
        public String getName() {
            return "Tester";
        }

        @Override
        public boolean canUseCommand(int level, String command) {
            return true;
        }

        @Override
        public World getEntityWorld() {
            return world;
        }

        @Override
        public MinecraftServer getServer() {
            return null;
        }

        @Override
        public void sendMessage(ITextComponent text) {
            told.add(text instanceof TextComponentTranslation t ? t.getKey() : text.getUnformattedText());
        }

        @Override
        public void setCommandStat(CommandResultStats.Type type, int amount) {
            told.add(type + " " + amount);
        }
    };

    /** The way a mod or a command block takes: the server's command handler, whose other commands of the game go to the game. */
    @Test
    void theServersHandlerRunsItHere() throws ReflectiveOperationException {
        world.setBlockState(new BlockPos(3, 64, 3), Blocks.STONE.getDefaultState());
        var server = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withServer().getServer();
        try (var game = new org.kylebeep.legacyconnector.GameEvents().running(server)) {
            var handler = MinecraftServer.mcc$instance().getCommandManager();
            assertEquals(1, handler.executeCommand(sender, "/testforblock 3 64 3 stone"));
            assertEquals(true, told.contains("commands.testforblock.success"));
            told.clear();
            assertEquals(0, handler.executeCommand(sender, "testforblock 3 64 3 dirt"));
            assertEquals(true, told.contains("commands.testforblock.failed.tile"));
        }
    }

    private String refused(String... words) {
        told.clear();
        return assertThrows(CommandException.class, () -> new CommandTestForBlock().execute(null, sender, words)).getMessage();
    }

    @Test
    void itComparesTheBlockItsStateAndItsTag() throws CommandException {
        world.setBlockState(new BlockPos(3, 64, 3), Blocks.STONE.getStateFromMeta(1), 2);
        world.setBlockState(new BlockPos(4, 64, 3), Blocks.CHEST.getDefaultState(), 2);
        var command = new CommandTestForBlock();
        command.execute(null, sender, new String[] {"3", "64", "3", "minecraft:stone"});
        assertEquals(List.of("AFFECTED_BLOCKS 0", "AFFECTED_BLOCKS 1", "commands.testforblock.success"), told);
        command.execute(null, sender, new String[] {"3", "64", "3", "stone", "1"});
        command.execute(null, sender, new String[] {"3", "64", "3", "stone", "-1"});
        assertEquals("commands.testforblock.failed.data", refused("3", "64", "3", "stone", "2"));
        assertEquals(List.of("AFFECTED_BLOCKS 0"), told);
        assertEquals("commands.testforblock.failed.tile", refused("3", "64", "3", "dirt"));
        assertEquals("commands.testforblock.outOfWorld", refused("300", "64", "3", "stone"));
        assertEquals("commands.testforblock.usage", refused("3", "64", "3"));
        assertEquals("commands.testforblock.failed.nbt", refused("4", "64", "3", "chest", "-1", "{Lock:\"key\"}"));
        assertEquals("commands.setblock.tagError", refused("4", "64", "3", "chest", "-1", "{Lock"));
    }
}
