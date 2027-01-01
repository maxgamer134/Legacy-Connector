package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/** A chunk's population that runs in the step of the chunk beside it. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class LateRegionTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        // the state ids are filled when the registries are baked, which a unit test never does
        var state = Blocks.BRICKS.defaultBlockState();
        if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
    }

    /** A finished chunk hands generation a stand-in that takes no entity: one spawned there was lost. */
    @Test
    void anEntityForAChunkTheStepDoesNotHoldWaits() throws Exception {
        var held = GenRegionForTests.empty();
        var region = Allocated.of(LateRegion.class);
        Allocated.set(region, LateRegion.class, "held", held);
        Allocated.set(region, WorldGenRegion.class, "cache", held.cache);
        Allocated.set(region, WorldGenRegion.class, "generatingStep", held.generatingStep);
        Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(-1, 0));
        Allocated.set(region, WorldGenRegion.class, "level", held.getLevel());
        BlockPos at = new BlockPos(-20, 70, 5);
        var near = Allocated.standingFor(new Object(), new BlockPos(-3, 70, 5));
        var beyond = Allocated.standingFor(new Object(), at);
        assertFalse(DeferredGenWrites.beyond(region, near), "a chunk the step holds takes it at once");
        DeferredGenWrites.dropped(() -> {
            assertTrue(region.addFreshEntity(beyond));
            assertTrue(((net.minecraft.world.level.chunk.ProtoChunk) held.getChunk(-2, 0)).getEntities().isEmpty(), "nothing goes into the chunk itself");
            assertTrue(DeferredGenWrites.entityWaits(held.getLevel(), at));
        });
        assertFalse(DeferredGenWrites.entityWaits(held.getLevel(), at), "it goes with the step that is undone");
    }

    /** A plain region, its own chunk's step: two chunks off the chunk may be finished. */
    @Test
    void anEntityTwoChunksOffWaits() throws Exception {
        var held = GenRegionForTests.readable(); // a step that reaches eight chunks, as the features step
        assertFalse(DeferredGenWrites.beyond(held, Allocated.standingFor(new Object(), new BlockPos(20, 70, 5))));
        assertTrue(DeferredGenWrites.beyond(held, Allocated.standingFor(new Object(), new BlockPos(40, 70, 5))));
    }

    /** A finished chunk hands generation tick lists that take nothing: a tick asked for there was lost. */
    @Test
    void aTickForAChunkTheStepDoesNotHoldWaits() throws Exception {
        var held = GenRegionForTests.empty(); // the step of chunk 0, 0
        var region = Allocated.of(LateRegion.class);
        Allocated.set(region, LateRegion.class, "held", held);
        Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(-1, 0));
        Allocated.set(region, WorldGenRegion.class, "level", held.getLevel());
        // what the game's own scheduleTick uses
        Allocated.set(region, WorldGenRegion.class, "levelData", Allocated.of(net.minecraft.world.level.storage.PrimaryLevelData.class));
        Allocated.set(region, WorldGenRegion.class, "subTickCount", new java.util.concurrent.atomic.AtomicLong());
        Allocated.set(region, WorldGenRegion.class, "blockTicks",
                new net.minecraft.world.ticks.WorldGenTickAccess<Block>(p -> held.getChunk(p.getX() >> 4, p.getZ() >> 4).getBlockTicks()));
        BlockPos beyond = new BlockPos(-20, 70, 5), near = new BlockPos(-3, 70, 5);
        DeferredGenWrites.dropped(() -> {
            region.scheduleTick(near, Blocks.BRICKS, 5);
            assertTrue(held.getChunk(-1, 0).getBlockTicks().hasScheduledTick(near, Blocks.BRICKS), "a chunk the step holds takes it at once");
            assertFalse(DeferredGenWrites.tickWaits(held.getLevel(), near));
            region.scheduleTick(beyond, Blocks.BRICKS, 5);
            assertFalse(held.getChunk(-2, 0).getBlockTicks().hasScheduledTick(beyond, Blocks.BRICKS), "nothing is written into the chunk itself");
            assertTrue(DeferredGenWrites.tickWaits(held.getLevel(), beyond));
        });
        assertFalse(DeferredGenWrites.tickWaits(held.getLevel(), beyond), "it goes with the step that is undone");
    }

    /** What a modern feature sets in a chunk beside the populated one that the running step does not hold is not lost. */
    @Test
    void aBlockForAChunkTheStepDoesNotHoldWaits() throws Exception {
        var held = GenRegionForTests.empty(); // the step of chunk 0, 0
        var region = Allocated.of(LateRegion.class);
        Allocated.set(region, LateRegion.class, "held", held);
        Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(-1, 0));
        Allocated.set(region, WorldGenRegion.class, "level", held.getLevel());
        assertTrue(region.holds(-1, 0));
        assertFalse(region.holds(-2, 0));
        BlockPos beyond = new BlockPos(-20, 70, 5);
        assertFalse(region.ensureCanWrite(beyond), "nothing may write into the chunk itself");
        DeferredGenWrites.dropped(() -> {
            assertTrue(region.setBlock(beyond, Blocks.BRICKS.defaultBlockState(), 2));
            assertSame(Blocks.BRICKS, DeferredGenWrites.pendingState(held.getLevel(), beyond).getBlock());
        });
        assertNull(DeferredGenWrites.pendingState(held.getLevel(), beyond));
    }

    /** Immediate updates run at the same places whichever of the four chunks was done last: it is decided by the clock, and the land comes from the seed. */
    @Test
    void whatALiquidReachesDoesNotDependOnTheChunkDoneLast() throws Exception {
        var held = GenRegionForTests.empty(); // chunk 0, 0 was the last one
        for (int[] centre : new int[][] {{0, 0}, {-1, 0}, {0, -1}, {-1, -1}}) {
            var region = Allocated.of(LateRegion.class);
            Allocated.set(region, LateRegion.class, "held", held);
            Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(centre[0], centre[1]));
            for (int x = -24; x < 40; x++) {
                for (int z = -24; z < 40; z++) {
                    boolean beside = x >= -8 && x < 24 && z >= -8 && z < 24;
                    org.junit.jupiter.api.Assertions.assertEquals(beside, org.kylebeep.legacyconnector.core.ImmediateUpdates.reaches(region,
                            centre[0] * 16 + x, centre[1] * 16 + z, 8), x + ", " + z + " of chunk " + centre[0] + ", " + centre[1]);
                }
            }
        }
    }

    /** A mod's liquid goes on into a chunk the running step does not hold; what it sets there waits, and is read back meanwhile. */
    @Test
    void aLiquidFlowsIntoAChunkTheStepDoesNotHold() throws Exception {
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
        var held = GenRegionForTests.empty(); // the step of chunk 0, 0
        var region = Allocated.of(LateRegion.class);
        Allocated.set(region, LateRegion.class, "held", held);
        Allocated.set(region, WorldGenRegion.class, "cache", held.cache);
        Allocated.set(region, WorldGenRegion.class, "generatingStep", held.generatingStep);
        Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(-1, 0));
        Allocated.set(region, WorldGenRegion.class, "level", held.getLevel());
        var ran = new java.util.ArrayList<Integer>();
        var west = new legacyconnector.v1_7_10.net.minecraft.block.Block(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock) {
            @Override
            public void updateTick(legacyconnector.v1_7_10.net.minecraft.world.World world, int x, int y, int z, java.util.Random random) {
                ran.add(x);
                world.setBlock(x - 1, y, z, this, 0, 2);
                world.scheduleBlockUpdate(x - 1, y, z, this, 5);
            }
        };
        west.mcc$modern = org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter.create(west).block();
        var state = ((Block) west.mcc$modern).defaultBlockState();
        if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
        DeferredGenWrites.dropped(() -> {
            var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
            legacyconnector.v1_7_10.net.minecraft.world.World.mcc$set$scheduledUpdatesAreImmediate(world, true);
            world.setBlock(-14, 70, 5, west, 0, 2);
            world.scheduleBlockUpdate(-14, 70, 5, west, 5);
            org.junit.jupiter.api.Assertions.assertEquals(java.util.stream.IntStream.rangeClosed(14, 24).mapToObj(x -> -x).toList(), ran);
            assertSame(west.mcc$modern, DeferredGenWrites.pendingState(held.getLevel(), new BlockPos(-20, 70, 5)).getBlock());
            assertTrue(held.getChunk(-2, 0).getBlockState(new BlockPos(-20, 70, 5)).isAir(), "nothing is written into the chunk itself");
        });
    }

    /** A chunk that was finished before the populated one takes no block of it, as when the generators ran in their own chunk's step; one finished since does. */
    @Test
    void aBlockForLandThatStoodBeforeIsDropped() throws Exception {
        var held = GenRegionForTests.empty();
        for (boolean stood : new boolean[] {true, false}) {
            var region = Allocated.of(LateRegion.class);
            Allocated.set(region, LateRegion.class, "held", held);
            Allocated.set(region, WorldGenRegion.class, "cache", held.cache);
            Allocated.set(region, WorldGenRegion.class, "generatingStep", held.generatingStep);
            if (stood) Allocated.set(region, LateRegion.class, "stood", LatePopulation.stood(-1, 0, (x, z) -> x == -2 && z == 0));
            Allocated.set(region, WorldGenRegion.class, "center", held.getChunk(-1, 0));
            Allocated.set(region, WorldGenRegion.class, "level", held.getLevel());
            BlockPos inside = new BlockPos(-20, 70, 5), beside = new BlockPos(-20, 70, 20), modern = new BlockPos(-21, 70, 5), other = new BlockPos(-22, 70, 5);
            DeferredGenWrites.dropped(() -> {
                assertTrue(region.setBlock(modern, Blocks.BRICKS.defaultBlockState(), 2) != stood);
                legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region).setBlock(-20, 70, 5, legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass, 0, 2);
                org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(region).setBlockState(
                        new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(-22, 70, 5), legacyconnector.v1_12_2.net.minecraft.init.Blocks.GRASS.getDefaultState(), 2);
                for (BlockPos at : new BlockPos[] {inside, modern, other}) {
                    assertTrue((DeferredGenWrites.pendingState(held.getLevel(), at) == null) == stood, "stood " + stood + ": " + at);
                }
                region.setBlock(beside, Blocks.BRICKS.defaultBlockState(), 2);
                assertSame(Blocks.BRICKS, DeferredGenWrites.pendingState(held.getLevel(), beside).getBlock(), "the chunk next to it was not finished");
            });
        }
    }

    /**
     * What a crash left is run in the step that gives its chunk light, and that step holds the chunk alone: one beside it may be finished or getting its
     * light on another thread. Chunks further off are not handed to it with every mod.
     */
    @Test
    void aChunkThatHoldsItselfAloneWritesNowhereElse() throws Exception {
        var all = GenRegionForTests.empty();
        var asked = new java.util.ArrayList<net.minecraft.world.level.ChunkPos>();
        var region = Allocated.of(LateRegion.class);
        Allocated.set(region, WorldGenRegion.class, "cache", net.minecraft.util.StaticCache2D.create(0, 0, 1, (x, z) -> all.cache.get(x, z)));
        Allocated.set(region, WorldGenRegion.class, "generatingStep", LateRegion.aloneStep());
        Allocated.set(region, WorldGenRegion.class, "center", all.getChunk(0, 0));
        Allocated.set(region, WorldGenRegion.class, "level", all.getLevel());
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            if (RegionChunks.writable(region, x, z)) asked.add(new net.minecraft.world.level.ChunkPos(x, z));
            boolean beside = Math.max(Math.abs(x), Math.abs(z)) <= 1;
            org.junit.jupiter.api.Assertions.assertEquals(beside, RegionChunks.readable(region, x, z), x + ", " + z);
        }
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of(new net.minecraft.world.level.ChunkPos(0, 0)), asked);
        BlockPos own = new BlockPos(5, 70, 5), beside = new BlockPos(20, 70, 5);
        assertTrue(region.ensureCanWrite(own));
        assertFalse(region.ensureCanWrite(beside));
        net.minecraft.world.entity.Entity entity = Allocated.standingFor(new Object(), beside);
        DeferredGenWrites.dropped(() -> {
            assertTrue(region.setBlock(beside, Blocks.BRICKS.defaultBlockState(), 2));
            assertSame(Blocks.BRICKS, DeferredGenWrites.pendingState(all.getLevel(), beside).getBlock());
            assertTrue(region.addFreshEntity(entity));
            assertTrue(DeferredGenWrites.entityWaits(all.getLevel(), beside));
        });
    }
}
