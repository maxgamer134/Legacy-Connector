package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.DeferredGenWrites;

/** A block that a tile entity sets when it is told that its chunk goes: the chunk's data is made already, the write waits for the next load. */
class UnloadingWritesTest {
    private static final BlockPos IN = new BlockPos(3, 70, 5), BESIDE = new BlockPos(16, 70, 5);
    private static BlockState STONE, GOLD;

    private BlocksLevel level;
    private LevelChunk going;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        STONE = Blocks.STONE.defaultBlockState();
        GOLD = Blocks.GOLD_BLOCK.defaultBlockState();
    }

    @BeforeEach
    void aChunkOfAirWithOneStone() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of(BESIDE, STONE)).withServer().writable();
        going = Allocated.of(LevelChunk.class);
        var sections = new LevelChunkSection[24];
        for (int i = 0; i < sections.length; i++) {
            sections[i] = Allocated.of(LevelChunkSection.class);
            Allocated.set(sections[i], LevelChunkSection.class, "states",
                    new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES));
        }
        Allocated.set(going, ChunkAccess.class, "chunkPos", new ChunkPos(0, 0));
        Allocated.set(going, ChunkAccess.class, "sections", sections);
        Allocated.set(going, ChunkAccess.class, "levelHeightAccessor", level);
        Allocated.set(going, LevelChunk.class, "level", level);
        going.getSection(going.getSectionIndex(70)).setBlockState(3, 70 & 15, 5, STONE);
    }

    private void leaving(Runnable callback) {
        UnloadingChunk.tiles(level, going, () -> UnloadingChunk.leaving(callback));
    }

    @Test
    void theWriteWaitsForTheNextLoadAndReadsAsWritten() {
        leaving(() -> {
            assertTrue(NeighbourUpdates.setBlock(level, IN, GOLD, 3));
            assertSame(GOLD, going.getBlockState(IN));
        });
        assertSame(GOLD, DeferredGenWrites.waitingInReach(level, IN));
        assertTrue(level.getBlockState(IN).isAir(), "nothing is written into a chunk that was loaded for it");
    }

    @Test
    void theLastOfTwoWritesStays() {
        leaving(() -> {
            NeighbourUpdates.setBlock(level, IN, GOLD, 3);
            NeighbourUpdates.setBlock(level, IN, STONE, 3);
        });
        assertSame(STONE, DeferredGenWrites.waitingInReach(level, IN));
    }

    @Test
    void theBlockThatStandsThereIsNoWrite() {
        leaving(() -> assertFalse(UnloadingChunk.keeps(level, IN, STONE, 3)));
        assertNull(DeferredGenWrites.waitingInReach(level, IN));
    }

    @Test
    void aBlockInAnotherChunkIsSetAtOnce() {
        leaving(() -> assertTrue(NeighbourUpdates.setBlock(level, BESIDE, GOLD, 3)));
        assertSame(GOLD, level.getBlockState(BESIDE));
        assertNull(DeferredGenWrites.waitingInReach(level, BESIDE));
    }

    /** The saving event's own rule stays: the old games did not keep what a mod changed there. */
    @Test
    void nothingIsKeptFromTheSavingEvent() {
        UnloadingChunk.during(level, going, true, () -> assertFalse(UnloadingChunk.keeps(level, IN, GOLD, 3)));
        assertNull(DeferredGenWrites.waitingInReach(level, IN));
        assertEquals(STONE, going.getBlockState(IN));
    }
}
