package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.CarvingMask;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_17_1.world.FuzzyOffsetBiomeZoomer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.FuzzyOffsetConstantColumnBiomeZoomer1171;
import org.kylebeep.legacyconnector.v1_17_1.world.NearestNeighborBiomeZoomer1171;

/** 1.16 dimension types, biome zoomers and carving masks (DimensionTypes1165, BiomeZoomer1171, Chunks1165). */
class Dimensions1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void aDimensionTypeOf116KeepsItsPartsAndTheOnes118Dropped() {
        var type = DimensionTypes1165.create(OptionalLong.of(6000L), false, true, true, false, 8.0D, true, true, false, false, true, 128,
                NearestNeighborBiomeZoomer1171.INSTANCE, Identifier.withDefaultNamespace("infiniburn_nether"),
                Identifier.withDefaultNamespace("the_nether"), 0.1F);
        assertEquals(0, type.minY());
        assertEquals(256, type.height());
        assertEquals(128, type.logicalHeight());
        assertEquals(8.0D, type.coordinateScale());
        assertTrue(type.piglinSafe());
        assertFalse(type.bedWorks());
        assertEquals(15, type.monsterSettings().monsterSpawnBlockLightLimit(), "1.16 counted block light in the 0..7 test, no separate limit");
        assertTrue(DimensionTypes1165.createDragonFight(type));
        assertSame(NearestNeighborBiomeZoomer1171.INSTANCE, DimensionTypes1165.biomeZoomer(type));

        var plain = DimensionTypes1165.create(OptionalLong.empty(), true, false, false, true, 1.0D, false, true, false, true, 256,
                Identifier.withDefaultNamespace("infiniburn_overworld"), Identifier.withDefaultNamespace("overworld"), 0.0F);
        assertFalse(DimensionTypes1165.createDragonFight(plain), "the fourteen-part constructor makes no dragon fight");
        assertSame(FuzzyOffsetBiomeZoomer1171.INSTANCE, DimensionTypes1165.biomeZoomer(plain));
    }

    /** The nether is written only when a mod's hook answers a generator of its own (BYG), not for the game's; a hook that throws loses its dimension only. */
    @Test
    void theNetherIsWrittenOnlyWithAModsGenerator() {
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup();
        var key = net.minecraft.world.level.dimension.LevelStem.NETHER;
        var type = net.minecraft.world.level.dimension.BuiltinDimensionTypes.NETHER;
        var settings = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.NOISE_SETTINGS, com.mojang.serialization.Lifecycle.stable());
        lookup.lookupOrThrow(net.minecraft.core.registries.Registries.NOISE_SETTINGS).listElements()
                .forEach(h -> settings.register(h.key(), h.value(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        var biomes = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        lookup.lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).listElements()
                .forEach(h -> biomes.register(h.key(), h.value(), net.minecraft.core.RegistrationInfo.BUILT_IN));
        var stems = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.LEVEL_STEM, com.mojang.serialization.Lifecycle.stable());
        ModDimensions1165.replaced(stems, key, type, () -> DimensionTypes1165.defaultNetherGenerator(biomes, settings, 5L));
        ModDimensions1165.replaced(stems, net.minecraft.world.level.dimension.LevelStem.END, net.minecraft.world.level.dimension.BuiltinDimensionTypes.END,
                () -> DimensionTypes1165.defaultEndGenerator(biomes, settings, 5L));
        ModDimensions1165.replaced(stems, key, type, () -> {
            throw new IllegalStateException("a mod's hook");
        });
        assertEquals(0, stems.size());
        var own = new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(new net.minecraft.world.level.biome.FixedBiomeSource(
                biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.WARPED_FOREST)),
                settings.getOrThrow(net.minecraft.world.level.levelgen.NoiseGeneratorSettings.NETHER));
        ModDimensions1165.replaced(stems, key, type, () -> own);
        assertSame(own, stems.getValueOrThrow(key).generator());
        assertEquals(type, stems.getValueOrThrow(key).type().unwrapKey().orElseThrow());
    }

    /** While the data is written the built-in registries hold mods' entries alone; the generators name the game's biomes and settings. */
    @Test
    void theGamesEntriesAreThereBeforeAWorldIs() {
        var end = net.minecraft.world.level.biome.Biomes.THE_END;
        var mods = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, Identifier.fromNamespaceAndPath("dimtest", "own"));
        var biomes = new net.minecraft.core.MappedRegistry<Biome>(net.minecraft.core.registries.Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        Biome own = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(end).value();
        biomes.register(mods, own, net.minecraft.core.RegistrationInfo.BUILT_IN);
        var all = ModDimensions1165.withGames(biomes, end);
        assertSame(own, all.getValue(mods));
        assertTrue(all.containsKey(end) && all.containsKey(net.minecraft.world.level.biome.Biomes.NETHER_WASTES));
        assertSame(all, ModDimensions1165.withGames(all, end), "a world's registry is taken as it is");
        var none = new net.minecraft.core.MappedRegistry<net.minecraft.world.level.levelgen.NoiseGeneratorSettings>(net.minecraft.core.registries.Registries.NOISE_SETTINGS,
                com.mojang.serialization.Lifecycle.stable());
        var settings = ModDimensions1165.withGames(none, net.minecraft.world.level.levelgen.NoiseGeneratorSettings.END);
        assertTrue(DimensionTypes1165.isGamesOwn(DimensionTypes1165.defaultNetherGenerator(all, settings, 5L)));
        assertTrue(DimensionTypes1165.isGamesOwn(DimensionTypes1165.defaultEndGenerator(all, settings, 5L)));
    }

    @Test
    void zoomersAnswerAs116() {
        var biomes = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
        Holder<Biome> a = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        Holder<Biome> b = biomes.getOrThrow(net.minecraft.world.level.biome.Biomes.DESERT);
        BiomeManager.NoiseBiomeSource source = (x, y, z) -> (x + z) % 2 == 0 ? a : b;
        assertSame(source.getNoiseBiome(1, 0, 0).value(), NearestNeighborBiomeZoomer1171.INSTANCE.getBiome(0L, 5, 70, 1, source));
        for (int x = 0; x < 16; x++) {
            assertSame(FuzzyOffsetBiomeZoomer1171.INSTANCE.getBiome(42L, x, 0, 3, source),
                    FuzzyOffsetConstantColumnBiomeZoomer1171.INSTANCE.getBiome(42L, x, 200, 3, source), "the column zoom is the fuzzy zoom at y 0");
            assertSame(new BiomeManager(source, 42L).getBiome(new net.minecraft.core.BlockPos(x, 64, 3)).value(),
                    FuzzyOffsetBiomeZoomer1171.INSTANCE.getBiome(42L, x, 64, 3, source));
        }
    }

    @Test
    void theCarvingBitSetWritesTheChunksMaskWith116Indices() {
        CarvingMask mask = new CarvingMask(384, -64);
        var bits = new Chunks1165.MaskView(mask, -64, 320);
        int index = 3 | 5 << 4 | 40 << 8;
        bits.set(index);
        assertTrue(mask.get(3, 40, 5));
        assertTrue(bits.get(index));
        assertFalse(bits.get(index + 1));
        bits.set(-1);
        assertFalse(bits.get(-1));
    }
}
