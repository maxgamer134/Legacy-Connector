package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkPyramid;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.NumberTablesReset;

/** A mod's own thread goes on with the world its generator was handed after the generation has ended (Mystcraft's profiler of ages, #308). */
@ExtendWith(NumberTablesReset.class)
class EndedRegionTest {
    /** What the last step makes of a chunk. */
    private static LevelChunk done;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        done = Allocated.of(LevelChunk.class);
    }

    /** A chunk's place in the region's cache: how far the chunk is, null once it was let go. */
    private static final class Holder extends GenerationChunkHolder {
        private final ChunkAccess chunk;
        private volatile ChunkStatus reached = ChunkStatus.FEATURES;

        Holder(ChunkAccess chunk) {
            super(chunk.getPos());
            this.chunk = chunk;
        }

        @Override public ChunkAccess getChunkIfPresentUnchecked(ChunkStatus status) {
            return reached == null || !status.isOrBefore(reached) ? null : status == ChunkStatus.FULL ? done : chunk;
        }

        @Override public int getTicketLevel() { return 0; }
        @Override public int getQueueLevel() { return 0; }
    }

    /** The game's own region class around chunk 0, 0, in its features step. */
    private static WorldGenRegion region() throws ReflectiveOperationException {
        var chunks = GenRegionForTests.empty();
        var region = Allocated.of(WorldGenRegion.class);
        Allocated.set(region, WorldGenRegion.class, "level", chunks.getLevel());
        Allocated.set(region, WorldGenRegion.class, "center", chunks.getChunk(0, 0));
        Allocated.set(region, WorldGenRegion.class, "generatingStep", ChunkPyramid.GENERATION_PYRAMID.getStepTo(ChunkStatus.FEATURES));
        Allocated.set(region, WorldGenRegion.class, "cache", StaticCache2D.<GenerationChunkHolder>create(0, 0, 1, (x, z) -> new Holder(chunks.getChunk(x, z))));
        return region;
    }

    private static void reached(WorldGenRegion region, int x, int z, ChunkStatus status) {
        ((Holder) region.cache.get(x, z)).reached = status;
    }

    private static <T> T elsewhere(Callable<T> what) throws Exception {
        var task = new FutureTask<>(what);
        var thread = new Thread(task, "a mod's own thread");
        thread.start();
        return task.get(30, java.util.concurrent.TimeUnit.SECONDS);
    }

    @Test
    void aRegionIsOverWithItsCentre() throws Exception {
        var region = region();
        assertFalse(RegionChunks.over(region), "its step runs");
        reached(region, 1, 0, null);
        assertFalse(RegionChunks.over(region), "a chunk beside the centre says nothing");
        reached(region, 0, 0, ChunkStatus.FULL);
        assertTrue(RegionChunks.over(region), "the centre is all done");
        reached(region, 0, 0, null);
        assertTrue(RegionChunks.over(region), "the centre was let go");
    }

    private interface Bound {
        <T> T in(WorldGenRegion region, Callable<T> what) throws Exception;
    }

    private static void check(WorldGenRegion region, Callable<LevelAccessor> access, Bound bound) throws Exception {
        assertSame(region, access.call());
        assertSame(region, elsewhere(access), "the generation still runs");
        for (var ended : new ChunkStatus[] {ChunkStatus.FULL, null}) {
            reached(region, 0, 0, ended);
            assertSame(region.getLevel(), elsewhere(access), "the live world answers, as in the old game");
            assertSame(region, elsewhere(() -> bound.in(region, access)), "a thread that generates with it");
            assertSame(region, access.call(), "the thread that made the view");
        }
    }

    @Test
    void theWorldOf1710() throws Exception {
        var region = region();
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        check(region, world::mcc$access, new Bound() {
            @Override
            public <T> T in(WorldGenRegion on, Callable<T> what) throws Exception {
                var before = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$enterRegion(on);
                try {
                    return what.call();
                } finally {
                    legacyconnector.v1_7_10.net.minecraft.world.World.mcc$leaveRegion(before);
                }
            }
        });
    }

    @Test
    void theWorldOf1122() throws Exception {
        var region = region();
        var world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((LevelAccessor) region);
        check(region, world::mcc$access, new Bound() {
            @Override
            public <T> T in(WorldGenRegion on, Callable<T> what) throws Exception {
                var before = legacyconnector.v1_12_2.net.minecraft.world.World.mcc$enterRegion(on);
                try {
                    return what.call();
                } finally {
                    legacyconnector.v1_12_2.net.minecraft.world.World.mcc$leaveRegion(before);
                }
            }
        });
    }

    /** The region's own answer for a chunk it does not hand out is an error with a whole crash report, once for each block asked for. */
    @Test
    void aChunkTheRegionRefusesIsNotAskedFor() throws Exception {
        var region = region();
        var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(region);
        assertSame(Blocks.AIR.defaultBlockState(), world.mcc$modernState(17, 70, 3));
        reached(region, 1, 0, null);
        assertTrue(region.hasChunkAt(new BlockPos(17, 70, 3)), "by its distance alone");
        assertNull(world.mcc$modernState(17, 70, 3));
        assertFalse(world.isBlockFullCube(17, 70, 3));
    }
}
