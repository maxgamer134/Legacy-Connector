package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MobSpawnSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_18_2.world.BiomeCategory1182;

/** The end's biome source in 1.16's shape, which mods' mixins move to. */
class EndBiomeSource1165Test {
    private static final Identifier POISE = Identifier.fromNamespaceAndPath("test", "poise_forest"), FOREST = Identifier.fromNamespaceAndPath("test", "forest");

    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static Biome biome(Object category) {
        Biome.BiomeBuilder b = new Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.5F).downfall(0.5F)
                .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY);
        BiomeTerrain1165.category(b, category);
        return BiomeTerrain1165.build(b);
    }

    private static Registry<Biome> registry() {
        MappedRegistry<Biome> r = new MappedRegistry<>(Registries.BIOME, Lifecycle.stable());
        for (ResourceKey<Biome> k : List.of(Biomes.THE_END, Biomes.END_HIGHLANDS, Biomes.END_MIDLANDS, Biomes.SMALL_END_ISLANDS, Biomes.END_BARRENS))
            r.register(k, biome(BiomeCategory1182.THEEND), RegistrationInfo.BUILT_IN);
        for (var e : Map.of(POISE, BiomeCategory1182.THEEND, FOREST, BiomeCategory1182.FOREST).entrySet()) {
            Biome b = biome(e.getValue());
            BiomeTerrain1165.named(e.getKey(), b);
            r.register(ResourceKey.create(Registries.BIOME, e.getKey()), b, RegistrationInfo.BUILT_IN);
        }
        return r.freeze();
    }

    @Test
    void theGamesEndPlusTheModsEndBiomes() {
        Registry<Biome> biomes = registry();
        EndBiomeSource1165 source = new EndBiomeSource1165(biomes, 5L);
        assertSame(biomes.getValue(Biomes.THE_END), source.getNoiseBiome(0, 10, 0, Climate.empty()).value());
        var possible = source.possibleBiomes().stream().map(h -> h.unwrapKey().orElseThrow().identifier()).collect(Collectors.toSet());
        assertEquals(6, possible.size());
        assertTrue(possible.contains(POISE));
        assertFalse(possible.contains(FOREST));
        assertFalse(EndBiomeSource1165.changed(), "no mixin here: the game's own source stays");
    }
}
