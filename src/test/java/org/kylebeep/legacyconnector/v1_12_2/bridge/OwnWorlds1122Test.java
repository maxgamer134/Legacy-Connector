package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import testmod1122.OwnWorld1122;

/** A world a 1.12.2 mod makes itself keeps its blocks in the provider it gives itself. */
class OwnWorlds1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void blocksStayWhereTheyArePut() {
        var world = new OwnWorld1122.Building();
        var pos = new BlockPos(-3, 70, 40);
        var stone = Blocks.STONE.getDefaultState();
        assertTrue(world.setBlockState(pos, stone, 3));
        assertSame(Blocks.STONE, world.getBlockState(pos).getBlock());
        assertFalse(world.setBlockState(pos, stone, 3), "nothing changed");
        assertFalse(world.isAirBlock(pos));
        assertTrue(world.isAirBlock(pos.up()));
        assertFalse(world.setBlockState(new BlockPos(0, 256, 0), stone, 3));
        assertFalse(world.setBlockState(new BlockPos(0, -1, 0), stone, 3));
        assertTrue(world.setBlockToAir(pos));
        assertTrue(world.isAirBlock(pos));
    }

    @Test
    void aBlockIsToldAndHasItsTileEntity() {
        var world = new OwnWorld1122.Building();
        var machine = new OwnWorld1122.Machine();
        var pos = new BlockPos(17, 5, -1);
        assertTrue(world.setBlockState(pos, machine.getDefaultState(), 3));
        assertEquals(java.util.List.of("added 17 5 -1"), machine.told);
        var part = assertInstanceOf(OwnWorld1122.Part.class, world.getTileEntity(pos));
        assertSame(part, world.getTileEntity(pos));
        assertSame(world, part.getWorld());
        assertEquals(pos, part.getPos());
        assertEquals(1, part.loads);
        assertEquals(java.util.List.of(part), World.mcc$get$loadedTileEntityList(world));
        world.getChunk(1, -1).onLoad();
        world.setBlockState(pos, Blocks.STONE.getDefaultState(), 3);
        assertEquals(java.util.List.of("added 17 5 -1", "broken"), machine.told);
        assertTrue(part.isInvalid());
        assertNull(world.getTileEntity(pos));
        assertEquals(java.util.List.of(), World.mcc$get$loadedTileEntityList(world));
    }

    @Test
    void theBlockBesideIsTold() {
        var world = new OwnWorld1122.Building();
        var machine = new OwnWorld1122.Machine();
        world.setBlockState(new BlockPos(0, 5, 0), machine.getDefaultState(), 2);
        machine.told.clear();
        world.setBlockState(new BlockPos(0, 6, 0), Blocks.STONE.getDefaultState(), 3);
        assertEquals(java.util.List.of("beside 6"), machine.told);
    }

    @Test
    void aServerWorldAsksItsClassForTheProvider() {
        var world = new OwnWorld1122.Simulation();
        assertEquals(1, world.asked);
        assertFalse(world.isBlockLoaded(new BlockPos(0, 64, 0)));
        world.setBlockState(new BlockPos(0, 64, 0), Blocks.STONE.getDefaultState(), 2);
        assertSame(Blocks.STONE, world.getBlockState(new BlockPos(0, 64, 0)).getBlock());
        assertTrue(world.isBlockLoaded(new BlockPos(0, 64, 0)));
        assertInstanceOf(OwnWorld1122.Chunks.class, World.mcc$get$chunkProvider(world));
    }

    @Test
    void aWorldThatAnswersItsBlocksItselfIsAskedForAir() {
        var world = new OwnWorld1122.Fake();
        world.there = Blocks.STONE.getDefaultState();
        assertFalse(world.isAirBlock(world.at));
        assertTrue(world.isAirBlock(world.at.up()));
        assertFalse(world.setBlockState(world.at.up(), world.there, 3));
        assertNull(world.getTileEntity(world.at));
    }
}
