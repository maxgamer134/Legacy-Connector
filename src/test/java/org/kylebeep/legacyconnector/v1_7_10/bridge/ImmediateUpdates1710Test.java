package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;

/** {@code scheduledUpdatesAreImmediate} as in 1.7.10: a scheduled update runs at once, or with a delay of one tick when the block does not need its updates. */
class ImmediateUpdates1710Test {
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
            super(Material.rock);
            this.needed = needed;
        }

        @Override
        public boolean requiresUpdates() {
            return needed;
        }

        @Override
        public void updateTick(World world, int x, int y, int z, Random random) {
            ran.add(x + (random == world.rand ? "" : " not the world's random"));
            if (x < last) {
                world.setBlock(x + 1, y, z, this, 0, 2);
                world.scheduleBlockUpdate(x + 1, y, z, this, 5);
            }
        }
    }

    private static Flow hosted(boolean needed, String name) {
        var block = new Flow(needed);
        block.mcc$modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(block).block();
        return block;
    }

    @Test
    void inAGenerationStepTheBlocksGoOnToTheirEnd() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(true, "chain");
        flow.last = 6;
        {
            World world = World.mcc$wrap(region);
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlock(3, 70, 5, flow, 0, 2);
            world.scheduleBlockUpdate(3, 70, 5, flow, 5);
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
        {
            World world = World.mcc$wrap(region);
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlock(22, 70, 5, flow, 0, 2);
            world.scheduleBlockUpdate(22, 70, 5, flow, 5);
        }
        assertEquals(List.of("22", "23"), flow.ran, "eight blocks further is the chunk the step may not write");
        assertEquals(List.of(), region.ticks);
    }

    @Test
    void aBlockThatNeedsNoUpdatesWaitsOneTick() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(false, "unneeded");
        {
            World world = World.mcc$wrap(region);
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlock(3, 70, 5, flow, 0, 2);
            world.scheduleBlockUpdate(3, 70, 5, flow, 5);
        }
        assertEquals(List.of(), flow.ran);
        assertEquals(List.of("3 70 5 itself 1"), region.ticks);
    }

    @Test
    void aBlockThatIsGoneAndAnUpdateFromASavedChunk() throws Exception {
        var region = GenRegionForTests.empty();
        var flow = hosted(true, "gone");
        {
            World world = World.mcc$wrap(region);
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.scheduleBlockUpdate(3, 70, 5, flow, 5);
            assertEquals(List.of(), region.ticks);
            world.setBlock(3, 70, 5, flow, 0, 2);
            world.mcc$schedule(3, 70, 5, flow, 5, 0);
        }
        assertEquals(List.of(), flow.ran);
        assertEquals(List.of("3 70 5 itself 5"), region.ticks, "an update from a saved chunk keeps its delay");
    }

    @Test
    void theGamesOwnBlocksAreDueWhenTheChunkIsThere() throws Exception {
        var region = GenRegionForTests.empty();
        {
            World world = World.mcc$wrap(region);
            World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlock(3, 70, 5, Blocks.flowing_water, 0, 2);
            world.scheduleBlockUpdate(3, 70, 5, Blocks.flowing_water, 5);
            world.setBlock(9, 70, 5, Blocks.stone, 0, 2);
            world.scheduleBlockUpdate(9, 70, 5, Blocks.stone, 5);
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
        World world = World.mcc$wrap(level);
        Flow needed = hosted(true, "live"), unneeded = hosted(false, "liveunneeded");
        level.put(new net.minecraft.core.BlockPos(3, 70, 5), ((net.minecraft.world.level.block.Block) needed.mcc$modern).defaultBlockState());
        level.put(new net.minecraft.core.BlockPos(9, 70, 5), ((net.minecraft.world.level.block.Block) unneeded.mcc$modern).defaultBlockState());
        World.mcc$set$scheduledUpdatesAreImmediate(world, true);
        world.scheduleBlockUpdate(3, 70, 5, needed, 5);
        assertEquals(List.of("3"), needed.ran);
        assertEquals(0, ticks.getAll().count());
        world.scheduleBlockUpdate(9, 70, 5, unneeded, 5);
        assertEquals(List.of(), unneeded.ran);
        assertEquals(List.of(1L), ticks.getAll().map(net.minecraft.world.ticks.ScheduledTick::triggerTick).toList());
    }

    /** An update from a saved chunk never asks for the switch, and keeps its priority. */
    @Test
    void anUpdateFromASavedChunkInTheRunningWorld() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().writable();
        var ticks = ticks(level);
        World world = World.mcc$wrap(level);
        Flow flow = hosted(true, "saved");
        level.put(new net.minecraft.core.BlockPos(3, 70, 5), ((net.minecraft.world.level.block.Block) flow.mcc$modern).defaultBlockState());
        World.mcc$set$scheduledUpdatesAreImmediate(world, true);
        world.func_147446_b(3, 70, 5, flow, 5, -1);
        assertEquals(List.of(), flow.ran);
        assertEquals(List.of("5 HIGH"), ticks.getAll().map(t -> t.triggerTick() + " " + t.priority()).toList());
    }

    private static net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block> ticks(net.minecraft.server.level.ServerLevel level) throws Exception {
        var all = new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block>(chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE);
        var ticks = new net.minecraft.world.ticks.LevelChunkTicks<net.minecraft.world.level.block.Block>();
        all.addContainer(new net.minecraft.world.level.ChunkPos(0, 0), ticks);
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockTicks", all);
        return ticks;
    }

    /** A mod dimension's generators have the dimension's one World: what one of them switches on is not on for the server or for another thread's generator. */
    @Test
    void anotherThreadsGeneratorDoesNotTakeTheDelayAway() throws Exception {
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().writable();
        var ticks = ticks(level);
        World world = World.mcc$wrap(level);
        Flow flow = hosted(true, "shared");
        level.put(new net.minecraft.core.BlockPos(3, 70, 5), ((net.minecraft.world.level.block.Block) flow.mcc$modern).defaultBlockState());
        var region = GenRegionForTests.empty();
        Allocated.set(region, GenRegionForTests.class, "level", level);
        var on = new java.util.concurrent.CountDownLatch(1);
        var goOn = new java.util.concurrent.CountDownLatch(1);
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(1)) {
            var generating = pool.submit(() -> {
                var previous = World.mcc$enterRegion(region);
                try {
                    World.mcc$set$scheduledUpdatesAreImmediate(world, true);
                    World.mcc$set$restoringBlockSnapshots(world, true);
                    on.countDown();
                    org.junit.jupiter.api.Assertions.assertTrue(goOn.await(30, java.util.concurrent.TimeUnit.SECONDS));
                    var again = World.mcc$enterRegion(region);
                    boolean kept = World.mcc$get$scheduledUpdatesAreImmediate(world);
                    World.mcc$leaveRegion(again);
                    return kept && World.mcc$get$scheduledUpdatesAreImmediate(world) && World.mcc$get$restoringBlockSnapshots(world);
                } finally {
                    World.mcc$leaveRegion(previous);
                }
            });
            try {
                org.junit.jupiter.api.Assertions.assertTrue(on.await(30, java.util.concurrent.TimeUnit.SECONDS));
                world.scheduleBlockUpdate(3, 70, 5, flow, 5);
                assertEquals(List.of(), flow.ran);
                assertEquals(List.of(5L), ticks.getAll().map(net.minecraft.world.ticks.ScheduledTick::triggerTick).toList(), "the update waits for its delay");
                org.junit.jupiter.api.Assertions.assertFalse(World.mcc$get$restoringBlockSnapshots(world), "the server's drops go on");
            } finally {
                goOn.countDown();
            }
            org.junit.jupiter.api.Assertions.assertTrue(generating.get(60, java.util.concurrent.TimeUnit.SECONDS), "the generator keeps what it set");
            org.junit.jupiter.api.Assertions.assertFalse(pool.submit(() -> {
                var previous = World.mcc$enterRegion(region);
                try {
                    return World.mcc$get$scheduledUpdatesAreImmediate(world);
                } finally {
                    World.mcc$leaveRegion(previous);
                }
            }).get(60, java.util.concurrent.TimeUnit.SECONDS), "a step ends with its switches");
        }
    }
}
