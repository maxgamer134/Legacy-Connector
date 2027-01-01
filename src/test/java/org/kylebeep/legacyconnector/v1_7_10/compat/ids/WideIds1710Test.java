package org.kylebeep.legacyconnector.v1_7_10.compat.ids;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.Arrays;
import legacyconnector.v1_7_10.com.falsepattern.endlessids.managers.BlockIDManager;
import legacyconnector.v1_7_10.com.falsepattern.endlessids.managers.BlockMetaManager;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk;
import legacyconnector.v1_7_10.net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** The raised id limits: as in 1.7.10 without the library, and biome ids above 255 in the chunks of a pack with it. */
class WideIds1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Chunk chunk() {
        return new Chunk(null, new Block[65536], new byte[65536], 3, 4);
    }

    @Test
    void aPackWithoutTheLibraryKeepsTheGamesLimits() {
        assertEquals(256, BiomeGenBase.getBiomeGenArray().length);
        assertEquals(256, Enchantment.enchantmentsList.length);
        assertEquals(31, WideIds1710.LAST_WATCHED);
        assertEquals(32, WideIds1710.POTIONS);
        assertEquals(65536, WideIds1710.potions(true));
        assertEquals(65536, WideIds1710.biomes(true));
        assertEquals(32768, WideIds1710.enchantments(true));
        assertEquals(65535, WideIds1710.lastWatched(true));
    }

    @Test
    void aNewChunksColumnsAreUnset() {
        short[] unset = new short[256];
        Arrays.fill(unset, (short) -1);
        assertArrayEquals(unset, chunk().getBiomeShortArray());
    }

    @Test
    void theColumnsAModSetsAreTheChunksBiomes() {
        Chunk chunk = chunk();
        short[] ids = new short[256];
        Arrays.fill(ids, (short) BiomeGenBase.desert.biomeID);
        chunk.setBiomeShortArray(ids);
        assertSame(ids, chunk.getBiomeShortArray());
        assertSame(BiomeGenBase.desert, chunk.getBiomeGenForWorldCoords(5, 6, null));
    }

    @Test
    void theGeneratorsWriteBothArrays() {
        Chunk chunk = chunk();
        chunk.mcc$setBiomeId(7, 21);
        assertEquals(21, chunk.getBiomeArray()[7]);
        assertEquals(21, chunk.getBiomeShortArray()[7]);
        chunk.mcc$setBiomeId(8, 300);
        assertEquals(300, chunk.getBiomeShortArray()[8]);
        assertEquals(21, chunk.getBiomeShortArray()[7]);
    }

    @Test
    void aSectionGoesThroughABuffer() {
        var from = new ExtendedBlockStorage(0, true);
        from.eid$setID(1, 2, 3, Block.getIdFromBlock(Blocks.stone));
        from.eid$setMetadata(1, 2, 3, 5);
        var ids = new BlockIDManager();
        var metas = new BlockMetaManager();
        ByteBuffer buffer = ByteBuffer.allocate(ids.maxPacketSizeCubic() + metas.maxPacketSizeCubic());
        ids.writeToBuffer(null, from, buffer);
        metas.writeToBuffer(null, from, buffer);
        assertEquals(0, buffer.remaining());
        buffer.flip();
        var to = new ExtendedBlockStorage(0, true);
        ids.readFromBuffer(null, to, buffer);
        metas.readFromBuffer(null, to, buffer);
        assertSame(from.getBlockByExtId(1, 2, 3), to.getBlockByExtId(1, 2, 3));
        assertEquals(5, to.getExtBlockMetadata(1, 2, 3));
        assertSame(Blocks.air, to.getBlockByExtId(3, 2, 1));
    }

    /** Stones 0 to 7 in steps of 1000, two materials, 8000 for a generated ore, 16000 for a small one; every other value drops as 0. */
    private static int ore(int meta) {
        int own = meta >= 16000 ? 16000 + meta % 8000 : meta % 8000;
        return meta % 1000 == 12 || meta % 1000 == 54 ? own : 0;
    }

    @Test
    void oresNoListNamesAreFoundByWhatTheyDrop() {
        var listed = new java.util.TreeSet<>(java.util.List.of(0, 12, 54, 1012, 16012, 16054));
        var found = WideIds1710.unlisted(listed, Short.MAX_VALUE, WideIds1710Test::ore);
        assertEquals(java.util.List.of(1054, 2012, 2054, 3012, 3054, 4012, 4054, 5012, 5054, 6012, 6054, 7012, 7054), found.subList(0, 13));
        assertTrue(found.contains(22054));
        assertFalse(found.contains(14012), "the generated twin drops as another value");
        assertFalse(found.contains(12), "listed already");
        assertEquals(27, found.size());
    }

    @Test
    void aBlockThatAnswersAnyNumberNamesNoSubtype() {
        var listed = new java.util.TreeSet<>(java.util.List.of(0, 100, 300));
        assertEquals(java.util.List.of(), WideIds1710.unlisted(listed, Short.MAX_VALUE, m -> m));
        assertEquals(java.util.List.of(), WideIds1710.unlisted(listed, Short.MAX_VALUE, m -> m & 1023));
        assertEquals(java.util.List.of(), WideIds1710.unlisted(listed, Short.MAX_VALUE, m -> 0));
        assertEquals(java.util.List.of(), WideIds1710.unlisted(listed, Short.MAX_VALUE, m -> {
            throw new IllegalStateException("not for this value");
        }));
    }
}
