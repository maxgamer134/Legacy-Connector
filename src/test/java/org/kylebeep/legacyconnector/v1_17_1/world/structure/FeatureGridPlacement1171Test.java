package org.kylebeep.legacyconnector.v1_17_1.world.structure;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.lang.reflect.Method;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_16_5.world.Noises1165;

/**
 * A 1.16 feature that picks its own chunk in a grid cell (it overrides {@code getPotentialFeatureChunk}, final in 1.16 and opened by a mod's access
 * transformer, as Structure Gel's {@code GelStructure}): the class loads, its structure set is written with the layer's feature grid placement, and
 * that placement picks the chunks the feature's own method picks (placement and locating both ask {@code getPotentialStructureChunk}).
 */
class FeatureGridPlacement1171Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    /** Structure Gel's rule: the cell of its own spacing, an offset below its own offset + 1, its own salt (the grid argument is not read). */
    static final class OwnGrid extends StructureFeature1171<NoneFeatureConfiguration> {
        OwnGrid() {
            super(NoneFeatureConfiguration.CODEC);
        }

        @Override
        public StructureStartFactory1171<NoneFeatureConfiguration> getStartFactory() {
            return null;
        }

        @Override
        public ChunkPos getPotentialFeatureChunk(StructureFeatureConfiguration1171 grid, long seed, WorldgenRandom random, int chunkX, int chunkZ) {
            int spacing = 20;
            int cellX = (int) Math.floor(chunkX / (float) spacing) * spacing;
            int cellZ = (int) Math.floor(chunkZ / (float) spacing) * spacing;
            int range = 5 + 1;
            Noises1165.setLargeFeatureWithSalt(random, seed, cellX, cellZ, 1234);
            return new ChunkPos(cellX + random.nextInt(range), cellZ + random.nextInt(range));
        }
    }

    @Test
    void anOverridingFeatureLoadsAndIsRecognised() {
        assertTrue(FeatureGridPlacement1171.picksOwnChunk(new OwnGrid()));
        assertFalse(FeatureGridPlacement1171.picksOwnChunk(new StructureFeature1171<NoneFeatureConfiguration>(NoneFeatureConfiguration.CODEC) {
            @Override
            public StructureStartFactory1171<NoneFeatureConfiguration> getStartFactory() {
                return null;
            }
        }));
    }

    @Test
    void itsSetPicksTheFeaturesOwnChunks() throws Exception {
        OwnGrid feature = new OwnGrid();
        Identifier id = Identifier.fromNamespaceAndPath("examplemod", "own_grid_tower");
        Method other = Class.forName("org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192")
                .getDeclaredMethod("other", ResourceKey.class, Identifier.class, Object.class);
        other.setAccessible(true);
        other.invoke(null, Registries.STRUCTURE, id, new ConfiguredStructureFeature1171<>(feature, NoneFeatureConfiguration.INSTANCE));

        StructureFeatureConfiguration1171 grid = new StructureFeatureConfiguration1171(20, 14, 1234);
        JsonObject set = Structures1171.structureSet(id.toString(), grid, true);
        JsonObject placementJson = set.getAsJsonObject("placement");
        assertEquals("legacyconnector:feature_grid", placementJson.get("type").getAsString());
        FeatureGridPlacement1171 placement = FeatureGridPlacement1171.CODEC.codec().parse(JsonOps.INSTANCE, placementJson).getOrThrow();
        assertEquals(id, placement.structure());
        assertEquals(20, placement.spacing());

        long seed = 987654321987L;
        int differs = 0;
        StructurePlacement plain = Structures1171Access.randomSpread(Structures1171.structureSet(id.toString(), grid));
        for (int x = -50; x <= 50; x += 7) {
            for (int z = -50; z <= 50; z += 9) {
                ChunkPos own = feature.getPotentialFeatureChunk(grid, seed, new WorldgenRandom(new LegacyRandomSource(0L)), x, z);
                assertEquals(own, placement.getPotentialStructureChunk(seed, x, z), "chunk " + x + "," + z);
                if (!own.equals(((net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement) plain).getPotentialStructureChunk(seed, x, z))) differs++;
            }
        }
        assertTrue(differs > 0, "the feature's own rule differs from the grid's spread (else this test shows nothing)");

        FeatureGridPlacement1171 regridded = placement.withGrid(30, 10, 77);
        assertInstanceOf(FeatureGridPlacement1171.class, regridded);
        assertEquals(id, regridded.structure());
        assertEquals(30, regridded.spacing());
    }

    /** Decodes a plain random spread set. */
    static final class Structures1171Access {
        static StructurePlacement randomSpread(JsonObject set) {
            return net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement.CODEC.codec()
                    .parse(JsonOps.INSTANCE, set.getAsJsonObject("placement")).getOrThrow();
        }
    }
}
