package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's biome leaves the small plants and the discs to its own decorator, which knows the numbers the mod gave it. */
class BiomePlants1710Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @Test
    void theVanillaBiomesPlantsAreNotListedToo() throws Exception {
        // the climates of forest, desert, swamp and jungle
        float[][] climates = {{0.7F, 0.8F}, {2.0F, 0.0F}, {0.8F, 0.9F}, {0.95F, 0.9F}};
        for (int i = 0; i < climates.length; i++) {
            var steps = json(new BiomeGenBase(233 + i, false) {}.setTemperatureRainfall(climates[i][0], climates[i][1])).getAsJsonArray("features");
            String all = steps.toString().replace(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.ID, ""); // that one places nothing in the land
            for (String plant : new String[] {"flower", "mushroom", "sugar_cane", "pumpkin", "cactus", "dead_bush", "waterlily", "minecraft:disk_"}) {
                assertFalse(all.contains(plant), () -> plant + " in " + all);
            }
            assertTrue(steps.get(9).toString().contains("legacyconnector:legacy_biome"), all);
            assertTrue(steps.get(6).toString().contains("ore_coal"), all);
            assertTrue(steps.get(8).toString().contains("spring_water"), all);
        }
    }

    @Test
    void aBiomeWithoutSpringsHasNone() throws Exception {
        var biome = new BiomeGenBase(237, false) {};
        biome.theBiomeDecorator.generateLakes = false;
        assertEquals(0, json(biome).getAsJsonArray("features").get(8).getAsJsonArray().size());
    }

    private static JsonObject json(BiomeGenBase biome) throws Exception {
        var json = LegacyBiomes.class.getDeclaredMethod("biomeJson", BiomeGenBase.class);
        json.setAccessible(true);
        return (JsonObject) json.invoke(null, biome);
    }
}
