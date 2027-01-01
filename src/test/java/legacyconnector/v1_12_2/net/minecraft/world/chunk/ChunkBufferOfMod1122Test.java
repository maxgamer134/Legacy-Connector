package legacyconnector.v1_12_2.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A generator's own buffer class that overrides the accessors and keeps its states itself: its chunks were read as all air, so the world was empty. */
@org.junit.jupiter.api.extension.ExtendWith(org.kylebeep.legacyconnector.NumberTablesReset.class)
class ChunkBufferOfMod1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
    }

    /** Shaped like the original's: nothing it is given reaches the class it extends, and an untouched place answers air. */
    private static final class OwnStore extends ChunkPrimer {
        private final IBlockState[] own = new IBlockState[65536];

        @Override
        public IBlockState getBlockState(int x, int y, int z) {
            IBlockState state = own[x << 12 | z << 8 | y];
            return state == null ? Blocks.AIR.getDefaultState() : state;
        }

        @Override
        public void setBlockState(int x, int y, int z, IBlockState state) {
            own[x << 12 | z << 8 | y] = state;
        }
    }

    private static ChunkPrimer with(ChunkPrimer primer, int y) {
        primer.setBlockState(3, y, 5, Blocks.STONE.getDefaultState());
        primer.setBlockState(4, y, 5, Blocks.AIR.getDefaultState());
        return primer;
    }

    @Test
    void whatItHoldsIsSeen() {
        ChunkPrimer primer = with(new OwnStore(), 70);
        assertTrue(primer.mcc$isSet(3, 70, 5), "the stone it keeps itself");
        assertFalse(primer.mcc$isSet(4, 70, 5), "air it was given");
        assertFalse(primer.mcc$isSet(5, 70, 3), "a place nobody touched");
        assertEquals(64, new Chunk(null, primer, 0, 0).getTopFilledSegment());
    }

    @Test
    void twoDifferentChunksAreNotCalledTheSame() {
        assertNotEquals(with(new OwnStore(), 70).mcc$contentHash(), with(new OwnStore(), 71).mcc$contentHash());
        assertEquals(with(new OwnStore(), 70).mcc$contentHash(), with(new OwnStore(), 70).mcc$contentHash());
    }

    @Test
    void theGamesOwnBufferAnswersAsBefore() {
        ChunkPrimer primer = with(new ChunkPrimer(), 70);
        assertTrue(primer.mcc$isSet(3, 70, 5));
        assertFalse(primer.mcc$isSet(4, 70, 5));
        assertFalse(primer.mcc$isSet(5, 70, 3));
        assertNotEquals(primer.mcc$contentHash(), with(new ChunkPrimer(), 71).mcc$contentHash());
    }
}
