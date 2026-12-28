package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyModLocks;
import org.kylebeep.legacyconnector.core.LegacyTickTurns;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GenerationFarReads;

/** Building a structure for its file never holds up the game: it ends when the server thread wants the mod's turn, or when no file comes of it. */
class StructurePreviewsTurnTest {
    private static final Identifier ID = Identifier.fromNamespaceAndPath("turntest", "tower");
    private static final ChunkPos POS = new ChunkPos(60_000, 60_000);

    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    private static StructurePreviews.Land land() throws Exception {
        var land = Allocated.of(StructurePreviews.Land.class);
        Allocated.set(land, StructurePreviews.Land.class, "chunks", new ConcurrentHashMap<ChunkPos, ProtoChunk>());
        Allocated.set(land, StructurePreviews.Land.class, "ground", PreviewGroundTest.ground());
        Allocated.set(land, net.minecraft.server.level.WorldGenRegion.class, "level", org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()));
        return land;
    }

    private static void read(StructurePreviews.Land land) {
        land.getChunk(POS.x, POS.z, ChunkStatus.EMPTY, true);
    }

    @Test
    void theBuildingEndsWhenATickWantsItsTurn() throws Exception {
        var land = land();
        var begun = new CountDownLatch(1);
        var lock = LegacyModLocks.of(StructurePreviewsTurnTest.class);
        var result = new StructurePreviews.Result[1];
        boolean[] failed = {false};
        var worker = new Thread(() -> result[0] = StructurePreviews.build(land, ID, l -> LegacyModLocks.serverSide(lock, () -> {
            for (long end = System.nanoTime() + 20_000_000_000L; System.nanoTime() < end; ) {
                read(l);
                begun.countDown();
            }
        }), failed));
        worker.start();
        assertTrue(begun.await(10, TimeUnit.SECONDS));
        int[] ticks = {0};
        long since = System.nanoTime();
        int asked = 0;
        try {
            while (ticks[0] == 0 && System.nanoTime() - since < 5_000_000_000L) {
                asked++;
                LegacyTickTurns.run(StructurePreviewsTurnTest.class, () -> ticks[0]++);
                Thread.sleep(50);
            }
        } finally {
            LegacyTickTurns.drop();
        }
        assertEquals(asked, ticks[0], "the callbacks put off run when the turn is back");
        worker.join(10_000);
        assertEquals(StructurePreviews.Result.STOPPED, result[0]);
        assertFalse(lock.isLocked());
        assertFalse(failed[0], "no failure of the mod");
    }

    @Test
    void aBuildingTooBigForAFileIsNotBuiltToItsEnd() throws Exception {
        var land = land();
        int[] blocks = {0};
        var result = StructurePreviews.build(land, ID, l -> {
            for (; blocks[0] < 1_000_000; blocks[0]++) {
                LegacyStructureFiles.wrote(l, new BlockPos(blocks[0] % 1000, 64, blocks[0] / 1000), Blocks.AIR.defaultBlockState(), Blocks.STONE_BRICKS.defaultBlockState());
                read(l);
            }
        }, new boolean[1]);
        assertEquals(StructurePreviews.Result.TOO_BIG, result);
        assertTrue(blocks[0] < 500_000, "went on to " + blocks[0]);
    }

    /** A castle wider than the land: past the edge nobody works out the terrain of the world, and the building can be ended there as well. */
    @Test
    void pastTheEdgeTheGroundGoesOn() throws Exception {
        var land = land();
        assertEquals(Blocks.SAND.defaultBlockState(), GenerationFarReads.state(land, new BlockPos(0, StructurePreviews.SURFACE - 1, 0)));
        assertEquals(Blocks.AIR.defaultBlockState(), GenerationFarReads.state(land, new BlockPos(0, StructurePreviews.SURFACE, 0)));
        int[] blocks = {0};
        var result = StructurePreviews.build(land, ID, l -> {
            for (; blocks[0] < 1_000_000; blocks[0]++) {
                var pos = new BlockPos(blocks[0] % 1000, 64, blocks[0] / 1000);
                GenerationFarReads.state(l, pos);
                LegacyGeneratorStructures.observeDeferred(l, pos, Blocks.STONE_BRICKS.defaultBlockState());
            }
        }, new boolean[1]);
        assertEquals(StructurePreviews.Result.TOO_BIG, result);
        assertTrue(blocks[0] < 500_000, "went on to " + blocks[0]);
    }

    @Test
    void onlyWhileTheGameHasTimeAndMemoryToSpare() {
        int left = StructurePreviews.FULL - 1, ticks = StructurePreviews.TICKS, there = StructurePreviews.ARRIVING_TICKS;
        long quick = StructurePreviews.BUSY_NANOS - 1;
        assertTrue(StructurePreviews.room(left, quick, ticks, there));
        assertFalse(StructurePreviews.room(StructurePreviews.FULL, quick, ticks, there), "memory");
        assertFalse(StructurePreviews.room(left, StructurePreviews.BUSY_NANOS, ticks, there), "slow ticks");
        assertFalse(StructurePreviews.room(left, quick, 0, there), "a server in the middle of a long tick");
        assertFalse(StructurePreviews.room(left, quick, ticks, there - 1), "somebody just arrived");
    }
}
