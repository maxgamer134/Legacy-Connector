package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/**
 * A mod keeps the world its generator was handed and reads it later on a thread of its own. The region has nothing left by then; the live world answers, as in
 * the old games, and no read is refused with a crash report (a save that waited for Mystcraft's profiler thread never ended).
 */
class KeptRegionReadsTest {
    private static final BlockPos AT = new BlockPos(3, 40, 5);

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
    }

    private static <T> T onItsOwnThread(Callable<T> read) throws Exception {
        try (var thread = Executors.newSingleThreadExecutor()) {
            return thread.submit(read).get();
        }
    }

    private static GenRegionForTests region() throws ReflectiveOperationException {
        var region = GenRegionForTests.readable();
        region.blocks.put(AT, Blocks.STONE.defaultBlockState());
        return region;
    }

    private static BlocksLevel live() throws ReflectiveOperationException {
        Map<BlockPos, BlockState> blocks = new HashMap<>();
        blocks.put(AT, Blocks.GOLD_BLOCK.defaultBlockState());
        return BlocksLevel.of(blocks).withServer();
    }

    @Test
    void aFinishedRegionAnswersFromTheLiveWorldIn1710() throws Exception {
        var region = region();
        var kept = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        region.over(live());
        assertSame(Blocks.GOLD_BLOCK.defaultBlockState(), onItsOwnThread(() -> kept.mcc$modernState(3, 40, 5)));
        assertSame(legacyconnector.v1_7_10.net.minecraft.init.Blocks.gold_block, onItsOwnThread(() -> kept.getBlock(3, 40, 5)));
        assertFalse(onItsOwnThread(() -> kept.isAirBlock(3, 40, 5)));
        assertTrue(onItsOwnThread(() -> kept.isBlockNormalCubeDefault(3, 40, 5, false)));
    }

    @Test
    void aFinishedRegionAnswersFromTheLiveWorldIn1122() throws Exception {
        var region = region();
        var kept = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
        region.over(live());
        assertSame(Blocks.GOLD_BLOCK.defaultBlockState(), onItsOwnThread(() -> kept.mcc$state(AT)));
    }

    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos AT1122 = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 40, 5);
    private static final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos AIR1122 = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(3, 41, 5);

    private static legacyconnector.v1_7_10.net.minecraft.world.World in1710(GenRegionForTests region) {
        return legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
    }

    private static legacyconnector.v1_12_2.net.minecraft.world.World in1122(GenRegionForTests region) {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region);
    }

    private static net.minecraft.world.level.block.entity.ChestBlockEntity chest() {
        return new net.minecraft.world.level.block.entity.ChestBlockEntity(AT, Blocks.CHEST.defaultBlockState());
    }

    /** A chest of the live world where the region had the chunk. */
    private static GenRegionForTests overAChest() throws ReflectiveOperationException {
        var region = region().over(BlocksLevel.of(Map.of(AT, Blocks.CHEST.defaultBlockState())).withServer());
        org.kylebeep.legacyconnector.Allocated.set(RegionChunks.letGo(region, 0, 0), net.minecraft.world.level.chunk.ChunkAccess.class, "blockEntities",
                new HashMap<>(Map.of(AT, chest())));
        return region;
    }

    /** A region whose step runs, with a chest of its own; the live world has none. */
    private static GenRegionForTests runningWithAChest() throws ReflectiveOperationException {
        var region = region().in(live()).withTiles();
        region.setBlock(AT, Blocks.CHEST.defaultBlockState(), 2);
        region.getChunk(AT).setBlockEntity(chest());
        return region;
    }

    private static net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome> cold() {
        return net.minecraft.core.Holder.direct(new net.minecraft.world.level.biome.Biome.BiomeBuilder().hasPrecipitation(true).temperature(0F).downfall(.5F)
                .specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY).generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build());
    }

    /** {@code there} in a dark world of a cold biome with air above it: the live one of a finished region, or that of a region whose step runs. */
    private static GenRegionForTests frost(net.minecraft.world.level.block.Block there, boolean finished) throws ReflectiveOperationException {
        var live = BlocksLevel.of(Map.of(AT, (finished ? there : Blocks.GOLD_BLOCK).defaultBlockState())).withServer().dark(cold());
        var region = region();
        if (finished) return region.over(live);
        region.blocks.put(AT, there.defaultBlockState());
        region.biome = cold();
        return region.in(live);
    }

    @Test
    void aTileEntityOfAFinishedRegionIsTheLiveWorldsIn1710() throws Exception {
        var kept = in1710(overAChest());
        assertTrue(onItsOwnThread(() -> kept.getTileEntity(3, 40, 5)) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest);
        assertNull(onItsOwnThread(() -> kept.getTileEntity(4, 40, 5)));
    }

    @Test
    void aTileEntityOfAFinishedRegionIsTheLiveWorldsIn1122() throws Exception {
        var kept = in1122(overAChest());
        assertTrue(onItsOwnThread(() -> kept.getTileEntity(AT1122)) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest);
        assertNull(onItsOwnThread(() -> kept.getTileEntity(AIR1122)));
    }

    /** The live world itself, asked by a thread that is not the server's: the game's own chest, nothing where nothing is. */
    @Test
    void aTileEntityOfTheLiveWorldOnAnotherThread() throws Exception {
        var level = (BlocksLevel) overAChest().getLevel();
        org.kylebeep.legacyconnector.Allocated.set(level.getServer(), net.minecraft.server.MinecraftServer.class, "running", true);
        var old = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        var newer = new legacyconnector.v1_12_2.net.minecraft.world.World(level) {};
        assertTrue(onItsOwnThread(() -> old.getTileEntity(3, 40, 5)) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest);
        assertTrue(onItsOwnThread(() -> newer.getTileEntity(AT1122)) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest);
        assertNull(onItsOwnThread(() -> old.getTileEntity(4, 40, 5)));
        assertNull(onItsOwnThread(() -> newer.getTileEntity(AIR1122)));
    }

    @Test
    void aTileEntityOfARunningRegionIsItsOwnIn1710() throws Exception {
        var running = in1710(runningWithAChest());
        assertTrue(onItsOwnThread(() -> running.getTileEntity(3, 40, 5)) instanceof legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest);
    }

    @Test
    void aTileEntityOfARunningRegionIsItsOwnIn1122() throws Exception {
        var running = in1122(runningWithAChest());
        assertTrue(onItsOwnThread(() -> running.getTileEntity(AT1122)) instanceof legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntityChest);
    }

    @Test
    void waterFreezesAndSnowFallsInTheDarkAndColdIn1710() throws Exception {
        for (boolean finished : new boolean[] {true, false}) {
            var water = in1710(frost(Blocks.WATER, finished));
            assertTrue(onItsOwnThread(() -> water.canBlockFreezeBody(3, 40, 5, true)), "finished " + finished);
            var stone = in1710(frost(Blocks.STONE, finished));
            assertFalse(onItsOwnThread(() -> stone.canBlockFreezeBody(3, 40, 5, true)), "finished " + finished);
            assertTrue(onItsOwnThread(() -> stone.canSnowAtBody(3, 41, 5, true)), "finished " + finished);
            assertFalse(onItsOwnThread(() -> stone.canSnowAtBody(3, 40, 5, true)), "finished " + finished);
        }
    }

    @Test
    void waterFreezesAndSnowFallsInTheDarkAndColdIn1122() throws Exception {
        for (boolean finished : new boolean[] {true, false}) {
            var water = in1122(frost(Blocks.WATER, finished));
            assertTrue(onItsOwnThread(() -> water.canBlockFreezeBody(AT1122, false)), "finished " + finished);
            var stone = in1122(frost(Blocks.STONE, finished));
            assertFalse(onItsOwnThread(() -> stone.canBlockFreezeBody(AT1122, false)), "finished " + finished);
            assertTrue(onItsOwnThread(() -> stone.canSnowAtBody(AIR1122, true)), "finished " + finished);
            assertFalse(onItsOwnThread(() -> stone.canSnowAtBody(AT1122, true)), "finished " + finished);
        }
    }

    /** Solid sides, whether it is loaded and light: all of them the live world's. */
    @Test
    void theOtherReadsOfAFinishedRegionAreTheLiveWorlds() throws Exception {
        var in1710 = in1710(frost(Blocks.STONE, true));
        assertTrue(onItsOwnThread(() -> in1710.blockExists(3, 40, 5)));
        assertTrue(onItsOwnThread(() -> in1710.isSideSolid(3, 40, 5, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP, false)));
        assertFalse(onItsOwnThread(() -> in1710.isSideSolid(3, 41, 5, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP, true)));
        assertTrue(onItsOwnThread(() -> in1710.isBlockNormalCubeDefault(3, 40, 5, false)));
        assertEquals(0, onItsOwnThread(() -> in1710.getSavedLightValue(legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky, 3, 41, 5)), "the live world is dark");
        var in1122 = in1122(frost(Blocks.STONE, true));
        assertTrue(onItsOwnThread(() -> in1122.isBlockLoaded(AT1122)));
        assertTrue(onItsOwnThread(() -> in1122.isSideSolid(AT1122, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, false)));
        assertFalse(onItsOwnThread(() -> in1122.isSideSolid(AIR1122, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP, true)));
        assertEquals(0, onItsOwnThread(() -> in1122.getLightFor(legacyconnector.v1_12_2.net.minecraft.world.EnumSkyBlock.SKY, AIR1122)), "the live world is dark");
    }

    /** Under a tree the old games went down through the leaves to the ground; the modern map of the ocean floor stops at them. */
    @Test
    void theGroundUnderATreeOfAFinishedRegion() throws Exception {
        var live = live();
        live.put(new BlockPos(3, 45, 5), Blocks.OAK_LEAVES.defaultBlockState());
        var region = region().over(live);
        assertEquals(41, onItsOwnThread(() -> in1710(region).getTopSolidOrLiquidBlock(3, 5)));
        assertEquals(41, onItsOwnThread(() -> in1122(region).getTopSolidOrLiquidBlock(AT1122)).getY());
    }

    @Test
    void aRunningRegionAnswersForItself() throws Exception {
        var region = region();
        assertNull(RegionChunks.letGo(region, 0, 0));
        assertSame(Blocks.STONE.defaultBlockState(), onItsOwnThread(() -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region).mcc$modernState(3, 40, 5)));
    }

    /** Past the chunks a step may ask for nothing was let go: what a generator reads there must not depend on what happens to be loaded. */
    @Test
    void whatAStepNeverHadIsNotTakenFromTheLevel() throws Exception {
        var region = region().over(live());
        assertNotNull(RegionChunks.letGo(region, 1, 1));
        assertNull(RegionChunks.letGo(region, 40, 0));
        assertTrue(RegionChunks.letGo(live(), 0, 0) == null, "a level is no region");
    }
}
