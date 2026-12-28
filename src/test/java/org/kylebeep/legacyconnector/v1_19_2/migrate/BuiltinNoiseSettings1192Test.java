package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeatureConfiguration1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureSettings1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.Structures1171;

/** The built-in noise settings registry before a world exists holds vanilla's settings, as 1.16 to 1.19.2 did. */
class BuiltinNoiseSettings1192Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.DEDICATED_SERVER);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @SuppressWarnings("unchecked")
    private static Registry<NoiseGeneratorSettings> registry() {
        return (Registry<NoiseGeneratorSettings>) BuiltinRegistries1192.registry("NOISE_GENERATOR_SETTINGS");
    }

    @Test
    void goingThroughItFindsVanillasSettings() {
        assertEquals(7, registry().entrySet().size());
        assertEquals(7, registry().stream().count());
        assertTrue(registry().registryKeySet().contains(NoiseGeneratorSettings.OVERWORLD));
        for (Map.Entry<ResourceKey<NoiseGeneratorSettings>, NoiseGeneratorSettings> e : registry().entrySet())
            assertEquals(e.getKey().identifier(), registry().getKey(e.getValue()));
    }

    @Test
    void anEntryIsFoundByKey() {
        NoiseGeneratorSettings s = registry().getValueOrThrow(NoiseGeneratorSettings.OVERWORLD);
        assertNotNull(s);
        assertSame(s, registry().getValue(NoiseGeneratorSettings.OVERWORLD));
    }

    @Test
    void aGridAddedToEveryEntryIsTheStructuresGrid() {
        StructureFeatureConfiguration1171 grid = new StructureFeatureConfiguration1171(12, 9, 432676512);
        StructureFeature1171<?> feature = StructureFeature1171.IGLOO;
        registry().entrySet().forEach(e -> Structures1171.settings(e.getValue()).structureConfig().put(feature, grid));
        assertSame(grid, Structures1171.settings((net.minecraft.world.level.chunk.ChunkGenerator) null).getConfig(feature));
        Structures1171.settings((net.minecraft.world.level.chunk.ChunkGenerator) null).structureConfig().put(feature, StructureSettings1171.DEFAULTS.get(feature));
    }
}
