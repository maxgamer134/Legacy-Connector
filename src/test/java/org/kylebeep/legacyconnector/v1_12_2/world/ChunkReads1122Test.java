package org.kylebeep.legacyconnector.v1_12_2.world;

import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;

/** A 1.12.2 chunk reads its sections itself: the answers are those of the game's chunk, also below, above and outside its corner. */
class ChunkReads1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theBlocksOfTheGamesChunk() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        var chunk = Allocated.of(LevelChunk.class);
        Allocated.set(chunk, ChunkAccess.class, "chunkPos", new net.minecraft.world.level.ChunkPos(-2, 3));
        Allocated.set(chunk, LevelChunk.class, "level", level);
        Allocated.set(chunk, ChunkAccess.class, "levelHeightAccessor", level);
        var sections = new LevelChunkSection[level.getSectionsCount()];
        for (int i = 0; i < sections.length; i++) {
            var states = new PalettedContainer<BlockState>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
            if (i != 6) {
                states.set(3, i % 16, 14, Blocks.STONE.defaultBlockState());
                states.set(0, 0, 0, Blocks.DIRT.defaultBlockState());
            }
            sections[i] = new LevelChunkSection(states, null);
        }
        Allocated.set(chunk, ChunkAccess.class, "sections", sections);
        var view = Chunk.mcc$of(null, chunk);
        int stones = 0;
        for (int y = level.getMinBuildHeight() - 20; y < level.getMaxBuildHeight() + 20; y++) {
            for (int[] at : new int[][] {{3, 14}, {0, 0}, {14, 3}, {-13, 30}}) {
                var state = chunk.getBlockState(new BlockPos((-2 << 4) + (at[0] & 15), y, (3 << 4) + (at[1] & 15)));
                assertSame(StatesBridge1122.toLegacy(state), view.getBlockState(at[0], y, at[1]), at[0] + " " + y + " " + at[1]);
                if (state.is(Blocks.STONE)) stones++;
            }
        }
        org.junit.jupiter.api.Assertions.assertEquals(2 * (sections.length - 1), stones);
    }
}
