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
}
