package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** {@code scheduledUpdatesAreImmediate} as in 1.12.2: a scheduled update runs at once, or with a delay of one tick when the block does not need its updates. */
class ImmediateUpdates1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    /** Each update sets the next block to the east and schedules that one's update, as a liquid does. */
    static class Flow extends Block {
        final List<String> ran = new ArrayList<>();
        final boolean needed;
        int last;

        Flow(boolean needed) {
            super(Material.ROCK);
            this.needed = needed;
        }

        @Override
        public boolean requiresUpdates() {
            return needed;
        }

        @Override
        public void updateTick(World world, BlockPos pos, IBlockState state, Random random) {
            assertSame(this, state.getBlock());
            ran.add(pos.getX() + (random == world.rand ? "" : " not the world's random"));
            if (pos.getX() < last) {
                world.setBlockState(pos.east(), getDefaultState(), 2);
                world.scheduleUpdate(pos.east(), this, 5);
            }
        }
    }

    private static Flow hosted(boolean needed, String name) {
        var block = new Flow(needed);
        block.setRegistryName(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("immediate", name));
        block.mcc$modern = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock(block, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of());
        return block;
    }

    @Test
    void inAGenerationStepTheBlocksGoOnToTheirEnd() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(true, "chain");
        flow.last = 6;
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlockState(new BlockPos(3, 70, 5), flow.getDefaultState(), 2);
            world.scheduleUpdate(new BlockPos(3, 70, 5), flow, 5);
        }
        assertEquals(List.of("3", "4", "5", "6"), flow.ran);
        assertEquals(List.of(), region.ticks, "nothing is left for later");
    }

    /** The old worlds asked for loaded chunks eight blocks around. */
    @Test
    void beyondTheStepsReachNothingRuns() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(true, "rim");
        flow.last = 30;
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlockState(new BlockPos(22, 70, 5), flow.getDefaultState(), 2);
            world.scheduleUpdate(new BlockPos(22, 70, 5), flow, 5);
        }
        assertEquals(List.of("22", "23"), flow.ran, "eight blocks further is the chunk the step may not write");
        assertEquals(List.of(), region.ticks);
    }

    @Test
    void aBlockThatNeedsNoUpdatesWaitsOneTick() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(false, "unneeded");
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlockState(new BlockPos(3, 70, 5), flow.getDefaultState(), 2);
            world.scheduleUpdate(new BlockPos(3, 70, 5), flow, 5);
        }
        assertEquals(List.of(), flow.ran);
        assertEquals(List.of("3 70 5 itself 1"), region.ticks);
    }

    @Test
    void aBlockThatIsGoneAndAnUpdateFromASavedChunk() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(true, "gone");
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.scheduleUpdate(new BlockPos(3, 70, 5), flow, 5);
            assertEquals(List.of(), region.ticks);
            world.setBlockState(new BlockPos(3, 70, 5), flow.getDefaultState(), 2);
            world.scheduleBlockUpdate(new BlockPos(3, 70, 5), flow, 5, 0);
        }
        assertEquals(List.of(), flow.ran);
        assertEquals(List.of("3 70 5 itself 5"), region.ticks, "an update from a saved chunk keeps its delay");
    }

    @Test
    void theGamesOwnBlocksAreDueWhenTheChunkIsThere() throws Exception {
        var region = GenRegionForTests.empty();
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlockState(new BlockPos(3, 70, 5), Blocks.FLOWING_WATER.getDefaultState(), 2);
            world.scheduleUpdate(new BlockPos(3, 70, 5), Blocks.FLOWING_WATER, 5);
            world.setBlockState(new BlockPos(9, 70, 5), Blocks.STONE.getDefaultState(), 2);
            world.scheduleUpdate(new BlockPos(9, 70, 5), Blocks.STONE, 5);
        }
        assertEquals(List.of("3 70 5 water 5", "3 70 5 water 0", "9 70 5 itself 0"), region.ticks.stream().distinct().toList(), "the first is from the placing");
    }

    @Test
    void inTheRunningWorld() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().writable();
        var all = new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        var ticks = new net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block>();
        all.addContainer(new net.minecraft.world.level.ChunkPos(0, 0), ticks);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockTicks", all);
        World world = WorldBridge1122.wrap(level);
        Flow needed = hosted(true, "live"), unneeded = hosted(false, "liveunneeded");
        level.put(new net.minecraft.core.BlockPos(3, 70, 5), ((net.minecraft.world.level.block.Block) needed.mcc$modern).defaultBlockState());
        level.put(new net.minecraft.core.BlockPos(9, 70, 5), ((net.minecraft.world.level.block.Block) unneeded.mcc$modern).defaultBlockState());
        World.mcc$set$scheduledUpdatesAreImmediate(world, true);
        world.scheduleUpdate(new BlockPos(3, 70, 5), needed, 5);
        assertEquals(List.of("3"), needed.ran);
        assertEquals(0, ticks.getAll().count());
        world.scheduleUpdate(new BlockPos(9, 70, 5), unneeded, 5);
        assertEquals(List.of(), unneeded.ran);
        assertEquals(List.of(1L), ticks.getAll().map(net.minecraft.world.ticks.ScheduledTick::triggerTick).toList());
    }

    /** {@code immediateBlockTick}: the update runs at once with the updates it schedules, also while the land is made. */
    @Test
    void aTickAskedForAtOnce() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(true, "atonce");
        flow.last = 6;
        try (var step = WorldBridge1122.generation(region)) {
            World world = step.world();
            world.setBlockState(new BlockPos(3, 70, 5), flow.getDefaultState(), 2);
            world.immediateBlockTick(new BlockPos(3, 70, 5), flow.getDefaultState(), world.rand);
            assertEquals(List.of("3", "4", "5", "6"), flow.ran);
            org.junit.jupiter.api.Assertions.assertFalse(World.mcc$get$scheduledUpdatesAreImmediate(world));
            assertEquals(List.of(), region.ticks);
            region.setBlock(new net.minecraft.core.BlockPos(9, 70, 5), net.minecraft.world.level.block.Blocks.WATER.defaultBlockState(), 2);
            world.immediateBlockTick(new BlockPos(9, 70, 5), Blocks.FLOWING_WATER.getDefaultState(), world.rand);
        }
        assertEquals(List.of("9 70 5 water 0"), region.ticks);
    }
}
