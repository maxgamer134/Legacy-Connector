package org.kylepitcock.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 1.16/1.17 structure spacing as 1.21.1 structure sets: the generated structure set decodes as a random spread with the grid's numbers (clamped where
 * 1.21.1's codec would reject them), and the chunk the 1.16 {@code getPotentialFeatureChunk} picks is the one 1.21.1's placement picks for that set.
 */
class StructureSpacing1171Test {

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static RandomSpreadStructurePlacement placement(JsonObject set) {
        return RandomSpreadStructurePlacement.CODEC.codec().parse(JsonOps.INSTANCE, set.getAsJsonObject("placement")).getOrThrow();
    }

    @Test
    void structureSetCarriesTheGrid() {
        JsonObject set = Structures1171.structureSet("examplemod:tower", new StructureFeatureConfiguration1171(32, 8, 14357618));
        assertEquals("examplemod:tower", set.getAsJsonArray("structures").get(0).getAsJsonObject().get("structure").getAsString());
        assertEquals("minecraft:random_spread", set.getAsJsonObject("placement").get("type").getAsString());
        RandomSpreadStructurePlacement p = placement(set);
        assertEquals(32, p.spacing());
        assertEquals(8, p.separation());
    }

    @Test
    void invalidGridsAreClamped() {
        // 1.16 mods ship spacing == separation (or a zero spacing) in configs; 1.21.1 requires separation < spacing
        RandomSpreadStructurePlacement same = placement(Structures1171.structureSet("examplemod:a", new StructureFeatureConfiguration1171(10, 10, 1)));
        assertEquals(10, same.spacing());
        assertEquals(9, same.separation());
        RandomSpreadStructurePlacement zero = placement(Structures1171.structureSet("examplemod:b", new StructureFeatureConfiguration1171(0, 0, 1)));
        assertEquals(1, zero.spacing());
        assertEquals(0, zero.separation());
    }

    @Test
    void legacyPotentialChunkMatchesTheStructureSet() {
        StructureFeature1171<NoneFeatureConfiguration> feature = new StructureFeature1171<>(NoneFeatureConfiguration.CODEC) {
            @Override
            public StructureStartFactory1171<NoneFeatureConfiguration> getStartFactory() {
                return null;
            }
        };
        StructureFeatureConfiguration1171 grid = new StructureFeatureConfiguration1171(24, 7, 165745296);
        RandomSpreadStructurePlacement placement = placement(Structures1171.structureSet("examplemod:c", grid));
        long seed = 1234567890123L;
        int checked = 0;
        for (int x = -60; x <= 60; x += 7) {
            for (int z = -60; z <= 60; z += 11) {
                WorldgenRandom random = new WorldgenRandom(new LegacyRandomSource(0L));
                ChunkPos legacy = feature.getPotentialFeatureChunk(grid, seed, random, x, z);
                assertEquals(placement.getPotentialStructureChunk(seed, x, z), legacy, "chunk " + x + "," + z);
                checked++;
            }
        }
        assertTrue(checked > 100);
    }
}
