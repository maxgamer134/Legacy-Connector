package org.kylebeep.legacyconnector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The level of the tests tells when the real one would load a chunk and wait for it. */
class BlocksLevelTest {
    private static final BlockPos HERE = new BlockPos(5, 60, 5), THERE = HERE.east(16);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BlocksLevel level() throws ReflectiveOperationException {
        return BlocksLevel.of(Map.of(HERE, Blocks.STONE.defaultBlockState(), THERE, Blocks.STONE.defaultBlockState())).withServer();
    }

    @Test
    void aQuestionAboutAChunkThatIsNotReadyFails() throws Exception {
        var level = level().asking(new ChunkPos(THERE));
        assertTrue(level.hasChunkAt(THERE), "the game says so of a chunk that is still being made");
        assertNull(level.getChunkSource().getChunkNow(1, 0));
        assertThrows(AssertionError.class, () -> level.getBlockState(THERE));
        assertThrows(AssertionError.class, () -> level.getFluidState(THERE));
        assertThrows(AssertionError.class, () -> level.getBlockEntity(THERE));
        assertThrows(AssertionError.class, () -> level.getChunk(THERE));
    }

    @Test
    void theOtherChunksAnswer() throws Exception {
        var level = level().asking(new ChunkPos(THERE));
        assertEquals(Blocks.STONE.defaultBlockState(), level.getBlockState(HERE));
        assertNull(level.getBlockEntity(HERE));
        assertEquals(Blocks.STONE.defaultBlockState(), level.getChunk(HERE).getBlockState(HERE));
    }

    @Test
    void withoutThatItAnswersForEveryPlace() throws Exception {
        assertEquals(Blocks.STONE.defaultBlockState(), level().getBlockState(THERE));
    }
}
