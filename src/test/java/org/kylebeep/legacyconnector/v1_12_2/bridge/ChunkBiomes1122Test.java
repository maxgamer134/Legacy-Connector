package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.init.Biomes;
import legacyconnector.v1_12_2.net.minecraft.world.biome.Biome;
import org.junit.jupiter.api.Test;

class ChunkBiomes1122Test {
    @Test
    void changedColumnsMarkTheirCells() {
        byte[] before = new byte[256];
        byte[] after = before.clone();
        assertNull(ChunkBiomes1122.changedCells(before, after));
        after[5 << 4 | 9] = (byte) 200; // x 9, z 5: cell x 2, z 1
        int[] cells = ChunkBiomes1122.changedCells(before, after);
        for (int i = 0; i < 16; i++) assertEquals(i == 1 * 4 + 2 ? 200 : -1, cells[i]);
    }

    /** 1.12.2 read the array itself: a biome a mod wrote is the column's from then on, not from the end of the tick. */
    @Test
    void aWrittenBiomeIsReadAtOnce() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var chunk = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.level.chunk.LevelChunk.class);
        assertNull(ChunkBiomes1122.written(chunk, 25, 5));
        byte plains = (byte) Biome.getIdForBiome(Biomes.PLAINS);
        byte[] array = ChunkBiomes1122.array(null, chunk, () -> {
            byte[] all = new byte[256];
            java.util.Arrays.fill(all, plains);
            return all;
        });
        array[5 << 4 | 9] = (byte) Biome.getIdForBiome(Biomes.DESERT);
        assertSame(Biomes.DESERT, ChunkBiomes1122.written(chunk, 25, 5));
        assertNull(ChunkBiomes1122.written(chunk, 24, 5));
        array[5 << 4 | 9] = plains;
        ChunkBiomes1122.flush();
        assertNull(ChunkBiomes1122.written(chunk, 25, 5));
    }

    /** A chunk of a mod's own answers with the biomes it was given. */
    @Test
    void aChunkOfItsOwn() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var chunk = new legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk(null, 0, 0);
        byte[] biomes = new byte[256];
        java.util.Arrays.fill(biomes, (byte) Biome.getIdForBiome(Biomes.PLAINS));
        biomes[5 << 4 | 9] = (byte) Biome.getIdForBiome(Biomes.DESERT);
        chunk.setBiomeArray(biomes);
        assertSame(Biomes.DESERT, chunk.getBiome(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(9, 64, 5), null));
        assertSame(Biomes.PLAINS, chunk.getBiome(new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(8, 64, 5), null));
    }
}
