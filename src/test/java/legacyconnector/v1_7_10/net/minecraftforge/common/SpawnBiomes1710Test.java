package legacyconnector.v1_7_10.net.minecraftforge.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraft.world.biome.WorldChunkManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Forge's {@code BiomeManager.addSpawnBiome}: the biome joins the ones a player may start in, once. */
class SpawnBiomes1710Test {
    @BeforeAll
    static void boot() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void aSpawnBiomeJoinsTheOnesAPlayerMayStartIn() {
        BiomeGenBase biome = BiomeGenBase.desert;
        assertFalse(WorldChunkManager.allowedBiomes.contains(biome));
        int before = WorldChunkManager.allowedBiomes.size();
        try {
            BiomeManager.addSpawnBiome(biome);
            BiomeManager.addSpawnBiome(biome);
            assertTrue(WorldChunkManager.allowedBiomes.contains(biome));
            assertEquals(before + 1, WorldChunkManager.allowedBiomes.size());
        } finally {
            BiomeManager.removeSpawnBiome(biome);
        }
        assertEquals(before, WorldChunkManager.allowedBiomes.size());
    }
}
