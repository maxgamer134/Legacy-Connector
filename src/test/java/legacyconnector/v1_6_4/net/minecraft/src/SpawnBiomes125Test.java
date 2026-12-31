package legacyconnector.v1_6_4.net.minecraft.src;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** {@code ModLoader.addSpawn} without biomes: FML 1.2.5's FMLClientHandler.getDefaultOverworldBiomes against the seven biomes of 1.3 and later. */
class SpawnBiomes125Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void a125ModsMobsLiveInEveryBiomeOfTheOverworld() {
        var old = List.of(ModLoader.mcc$spawnBiomes("1.2.5"));
        assertEquals(21, old.size());
        for (int id = 0; id < 23; id++) assertEquals(id != 8 && id != 9, old.contains(BiomeGenBase.getBiomeGenArray()[id]), "biome " + id);
    }

    @Test
    void laterOnesInSeven() {
        for (String version : new String[] {"1.3.2", "1.4.7", "1.6.4", null}) {
            var biomes = List.of(ModLoader.mcc$spawnBiomes(version));
            assertEquals(7, biomes.size(), version);
            assertTrue(biomes.contains(BiomeGenBase.jungle));
            assertFalse(biomes.contains(BiomeGenBase.ocean));
        }
    }
}
