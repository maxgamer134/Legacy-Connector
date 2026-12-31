package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import java.util.Collections;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeFeature;
import testmod1122.OreDecorator1122;

/** A mod's overworld biome has the modern ores: its decorator's own ore pass makes only what the mod changed. */
class OverworldOres1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    @Test
    void onlyTheModsOwnVeinsComeOnTop() {
        var decorator = new OreDecorator1122();
        LegacyBiomeFeature.decorating(() -> {
            decorator.ores();
            return null;
        });
        assertEquals(0, Collections.frequency(decorator.veins, "coal"));
        assertEquals(20, Collections.frequency(decorator.veins, "emerald for iron"));
        assertEquals(2, Collections.frequency(decorator.veins, "gold in sand"));
    }

    @Test
    void aCopiedPassAddsOnlyWhatIsMoreThanTheGames() {
        var decorator = new OreDecorator1122();
        LegacyBiomeFeature.decorating(() -> {
            decorator.copiedPass(20);
            return null;
        });
        assertEquals(0, decorator.veins.size());
        LegacyBiomeFeature.decorating(() -> {
            decorator.copiedPass(25);
            return null;
        });
        assertEquals(5, decorator.veins.size());
        decorator.veins.clear();
        decorator.copiedPass(20);
        assertEquals(20, Collections.frequency(decorator.veins, "coal"));
        assertEquals(10, Collections.frequency(decorator.veins, "granite"));
    }

    /** 1.12.2's decorate makes the settings and every vein before genDecorations, over what a constructor set. */
    @Test
    void theVeinsAreThereWhenTheDecorationsStart() {
        var seen = new java.util.ArrayList<Object>();
        var mine = new legacyconnector.v1_12_2.net.minecraft.world.gen.feature.WorldGenBigMushroom();
        new legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeDecorator() {
            {
                coalGen = mine;
            }

            @Override
            public void genDecorations(legacyconnector.v1_12_2.net.minecraft.world.biome.Biome biome, legacyconnector.v1_12_2.net.minecraft.world.World world,
                    java.util.Random random) {
                assertEquals(10, chunkProviderSettings.dirtCount);
                java.util.Collections.addAll(seen, dirtGen, gravelOreGen, graniteGen, dioriteGen, andesiteGen, coalGen, ironGen, goldGen, redstoneGen, diamondGen, lapisGen);
            }
        }.decorate(null, new java.util.Random(1), null, new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 0, 0));
        assertEquals(11, seen.size());
        assertFalse(seen.contains(null));
        assertFalse(seen.contains(mine));
    }

    @Test
    void whatAModAddsAfterTheGamesPassIsMade() {
        var decorator = new OreDecorator1122();
        LegacyBiomeFeature.decorating(() -> {
            decorator.oresAndMore(5);
            return null;
        });
        assertEquals(5, Collections.frequency(decorator.veins, "coal"));
    }

    @Test
    void aModsOwnDimensionGetsThemAll() {
        var decorator = new OreDecorator1122();
        decorator.ores();
        assertEquals(20, Collections.frequency(decorator.veins, "coal"));
        assertEquals(20, Collections.frequency(decorator.veins, "emerald for iron"));
        assertEquals(2, Collections.frequency(decorator.veins, "gold in sand"));
    }

    @Test
    void theBiomeListsNothingItsDecoratorMakes() {
        for (String analog : new String[] {"plains", "desert", "swamp", "windswept_hills"}) {
            var json = new JsonObject();
            LegacyBiomes1122.inheritAnalog(json, analog, true);
            assertTrue(json.toString().contains(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.ID));
            String features = json.get("features").toString().replace(org.kylebeep.legacyconnector.core.worldgen.LegacyFlowerFeature.ID, ""); // that one places nothing in the land
            for (String made : new String[] {"disk_", "flower", "mushroom", "sugar_cane", "pumpkin", "cactus", "dead_bush", "waterlily", "trees", "patch_grass"}) {
                assertFalse(features.contains(made), analog + " lists " + made);
            }
            for (String kept : new String[] {"ore_coal_upper", "ore_iron_middle", "spring_water", "monster_room", "legacyconnector:legacy_biome"}) {
                assertTrue(features.contains(kept), analog + " lists no " + kept);
            }
            var dry = new JsonObject();
            LegacyBiomes1122.inheritAnalog(dry, analog, false);
            assertFalse(dry.toString().contains("spring_"));
        }
    }
}
