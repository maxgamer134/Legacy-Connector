package org.kylebeep.legacyconnector.v1_18_2.world;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.neoforged.neoforge.common.world.BiomeGenerationSettingsBuilder;
import org.kylebeep.legacyconnector.core.worldgen.DistinctPlacement;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Atmospheric's rainforest (1.16.5) takes the game's features by name in its BiomeLoadingEvent, in an order of its own: shared with the game's
 * old-growth pine taiga, that was a feature order cycle and no chunk could be decorated. The 1.16 biome gets its own copy of each.
 */
class OwnLoadedFeatures1165Test {
    @BeforeAll
    static void boot() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static Holder<PlacedFeature> placed(int chance) {
        return Holder.direct(new PlacedFeature(Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, NoneFeatureConfiguration.INSTANCE)),
                List.of(RarityFilter.onAverageOnceEvery(chance))));
    }

    private static List<HolderSet<PlacedFeature>> steps(BiomeGenerationSettingsBuilder g) {
        return java.util.Arrays.stream(GenerationStep.Decoration.values()).map(s -> (HolderSet<PlacedFeature>) HolderSet.direct(g.getFeatures(s))).toList();
    }

    @Test
    void featuresAddedWhileLoadingBecomeTheBiomesOwn() {
        Holder<PlacedFeature> a = placed(3), b = placed(5);
        BiomeGenerationSettingsBuilder game = new BiomeGenerationSettingsBuilder(BiomeGenerationSettings.EMPTY);
        game.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, a);
        game.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, b);
        BiomeGenerationSettingsBuilder mod = new BiomeGenerationSettingsBuilder(BiomeGenerationSettings.EMPTY);
        mod.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, b);
        mod.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, a);
        Holder<PlacedFeature> own = Holder.direct(new PlacedFeature(a.value().feature(), List.of(new DistinctPlacement("test:mod#9/0"))));
        mod.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, own);
        List<BiomeGenerationSettingsBuilder> both = List.of(game, mod);
        assertThrows(IllegalStateException.class, () -> FeatureSorter.buildFeaturesPerStep(both, OwnLoadedFeatures1165Test::steps, true),
                "shared features in opposite orders are a cycle");

        assertEquals(2, Biomes1182.ownLoadedFeatures1165(Identifier.fromNamespaceAndPath("test", "mod"), mod));
        List<Holder<PlacedFeature>> list = mod.getFeatures(GenerationStep.Decoration.VEGETAL_DECORATION);
        assertEquals(3, list.size());
        assertSame(b.value().feature(), list.get(0).value().feature(), "the copy places the same configured feature");
        assertEquals(2, list.get(0).value().placement().size(), "with the biome's step appended");
        assertSame(own, list.get(2), "a feature that is the biome's own already stays");
        assertDoesNotThrow(() -> FeatureSorter.buildFeaturesPerStep(both, OwnLoadedFeatures1165Test::steps, true));
    }
}
