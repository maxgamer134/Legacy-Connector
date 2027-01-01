package org.kylebeep.legacyconnector.v1_7_10.dimension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** {@code BiomeManager.addSpawnBiome} and {@code removeSpawnBiome} edit the chunk managers' own list, which each manager copies when it is made. */
class SpawnBiomesTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void of1710() {
        var desert = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.desert;
        var plains = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.plains;
        var list = legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.allowedBiomes;
        var before = new ArrayList<>(list);
        try {
            assertFalse(list.contains(desert));
            legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.addSpawnBiome(desert);
            legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.addSpawnBiome(desert);
            assertEquals(1, list.stream().filter(b -> b == desert).count());
            assertTrue(manager1710().getBiomesToSpawnIn().contains(desert));
            legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.removeSpawnBiome(desert);
            legacyconnector.v1_7_10.net.minecraftforge.common.BiomeManager.removeSpawnBiome(plains);
            assertFalse(list.contains(desert));
            assertFalse(manager1710().getBiomesToSpawnIn().contains(plains));
        } finally {
            list.clear();
            list.addAll(before);
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager manager1710() {
        return new legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager(1L, legacyconnector.v1_7_10.net.minecraft.world.WorldType.DEFAULT);
    }

    /** The old class of one biome did not answer the question itself. */
    @Test
    void aManagerOfOneBiomeHasTheSameList() {
        var hell = legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase.hell;
        assertEquals(legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager.allowedBiomes,
                new legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManagerHell(hell, 0.0F).getBiomesToSpawnIn());
    }

    @Test
    void of1122() {
        var list = legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider.allowedBiomes;
        var before = new ArrayList<>(list);
        var desert = legacyconnector.v1_12_2.net.minecraft.init.Biomes.DESERT;
        assertEquals(List.of(legacyconnector.v1_12_2.net.minecraft.init.Biomes.FOREST, legacyconnector.v1_12_2.net.minecraft.init.Biomes.PLAINS,
                legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA, legacyconnector.v1_12_2.net.minecraft.init.Biomes.TAIGA_HILLS,
                legacyconnector.v1_12_2.net.minecraft.init.Biomes.FOREST_HILLS, legacyconnector.v1_12_2.net.minecraft.init.Biomes.JUNGLE,
                legacyconnector.v1_12_2.net.minecraft.init.Biomes.JUNGLE_HILLS), before);
        try {
            legacyconnector.v1_12_2.net.minecraftforge.common.BiomeManager.addSpawnBiome(desert);
            assertTrue(new legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle(desert).getBiomesToSpawnIn().contains(desert));
            legacyconnector.v1_12_2.net.minecraftforge.common.BiomeManager.removeSpawnBiome(desert);
            assertEquals(before, new legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProviderSingle(desert).getBiomesToSpawnIn());
        } finally {
            list.clear();
            list.addAll(before);
        }
    }
}
