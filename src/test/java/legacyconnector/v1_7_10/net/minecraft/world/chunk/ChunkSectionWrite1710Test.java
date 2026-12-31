package legacyconnector.v1_7_10.net.minecraft.world.chunk;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.7.10: after setStorageArrays the chunk holds what the sections hold; func_150809_p marks a chunk populated and lit. */
class ChunkSectionWrite1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** A chunk that keeps what is written to it in a map. */
    private static final class Kept extends Chunk {
        final Map<String, Block> blocks = new HashMap<>();
        final Map<String, Integer> metas = new HashMap<>();

        Kept() {
            super(null, 0, 0);
        }

        @Override
        public Block getBlock(int x, int y, int z) {
            return blocks.getOrDefault(x + "," + y + "," + z, Blocks.air);
        }

        @Override
        public int getBlockMetadata(int x, int y, int z) {
            return metas.getOrDefault(x + "," + y + "," + z, 0);
        }

        @Override
        public void mcc$rawStorageWrite(int x, int y, int z, Block block, int meta) {
            blocks.put(x + "," + y + "," + z, block);
            metas.put(x + "," + y + "," + z, meta);
        }
    }

    @Test
    void theSectionsReplaceWhatStandsThere() {
        Kept chunk = new Kept();
        chunk.blocks.put("0,0,0", Blocks.stone);
        ExtendedBlockStorage[] given = new ExtendedBlockStorage[16];
        given[1] = new ExtendedBlockStorage(16, true);
        given[1].func_150818_a(1, 2, 3, Blocks.planks);
        given[1].setExtBlockMetadata(1, 2, 3, 2);
        chunk.mcc$writeSections(given);
        assertSame(Blocks.air, chunk.getBlock(0, 0, 0));
        assertSame(Blocks.planks, chunk.getBlock(1, 18, 3));
        assertEquals(2, chunk.getBlockMetadata(1, 18, 3));
    }

    @Test
    void aSectionPutIntoTheChunksOwnArrayIsTakenOver() {
        Kept chunk = new Kept();
        chunk.blocks.put("0,0,0", Blocks.stone);
        chunk.blocks.put("0,32,0", Blocks.stone);
        ExtendedBlockStorage[] own = chunk.getBlockStorageArray();
        own[1] = new ExtendedBlockStorage(16, true);
        own[1].func_150818_a(1, 2, 3, Blocks.planks);
        own[2] = null;
        chunk.mcc$writeSections(own);
        assertSame(Blocks.stone, chunk.getBlock(0, 0, 0)); // the chunk's own view stays as it is
        assertSame(Blocks.planks, chunk.getBlock(1, 18, 3));
        assertSame(Blocks.air, chunk.getBlock(0, 32, 0));
        chunk.blocks.put("1,18,3", Blocks.stone);
        assertSame(Blocks.stone, chunk.getBlockStorageArray()[1].getBlockByExtId(1, 2, 3)); // and shows the chunk again
    }

    @Test
    void lightingAChunkMarksItPopulated() {
        Chunk.mcc$beginDetached();
        Chunk chunk;
        try {
            chunk = new Chunk(null, 0, 0);
        } finally {
            Chunk.mcc$endDetached();
        }
        chunk.func_150809_p();
        assertTrue(Chunk.mcc$get$isTerrainPopulated(chunk));
        assertTrue(chunk.isLightPopulated);
    }
}
