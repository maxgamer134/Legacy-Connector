package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** 1.16.5's {@code applyCarvers} gave a carver the sea level of its dimension's noise settings. */
class CarverSeaLevel1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** The context as the mixin leaves it (HostedLandMixinsTest puts it into the game's class). */
    private static final class AtSeaLevel extends CarvingContext implements CarvingSeaLevel1165 {
        private final int seaLevel;

        private AtSeaLevel(NoiseBasedChunkGenerator generator, LevelHeightAccessor level, int seaLevel) {
            super(generator, RegistryAccess.EMPTY, level, null, null, null);
            this.seaLevel = seaLevel;
        }

        @Override
        public int legacyconnector$seaLevel() {
            return seaLevel;
        }
    }

    private static final class Asked extends WorldCarver1165 {
        private int seaLevel = -1;

        private Asked() {
            super(null);
        }

        @Override
        public boolean carve(ChunkAccess chunk, Function<BlockPos, Biome> biomes, Random random, int seaLevel, int chunkX, int chunkZ, int originX, int originZ,
                BitSet mask, CarverConfiguration config) {
            this.seaLevel = seaLevel;
            return false;
        }
    }

    @Test
    void theCarverIsToldItsDimensionsSeaLevel() throws Exception {
        var level = LevelHeightAccessor.create(-64, 384);
        var generator = Allocated.of(NoiseBasedChunkGenerator.class);
        Allocated.set(generator, NoiseBasedChunkGenerator.class, "settings", Holder.direct(NoiseGeneratorSettings.dummy()));
        var chunk = new ProtoChunk(new ChunkPos(2, -3), net.minecraft.world.level.chunk.UpgradeData.EMPTY, level,
                biomes(), null);
        for (int sea : new int[] {63, 40}) {
            var carver = new Asked();
            carver.carve(new AtSeaLevel(generator, level, sea), null, chunk, pos -> null, net.minecraft.util.RandomSource.create(1), null, new ChunkPos(2, -3), new CarvingMask(384, -64));
            assertEquals(sea, carver.seaLevel);
        }
        assertEquals(63, CarvingSeaLevel1165.of(null));
    }

    private static MappedRegistry<Biome> biomes() {
        MappedRegistry<Biome> registry = new MappedRegistry<>(Registries.BIOME, com.mojang.serialization.Lifecycle.stable());
        net.minecraft.core.Registry.register(registry, net.minecraft.world.level.biome.Biomes.PLAINS, new Biome.BiomeBuilder().hasPrecipitation(false).temperature(0.5F)
                .downfall(0.5F).specialEffects(new net.minecraft.world.level.biome.BiomeSpecialEffects.Builder().fogColor(0).waterColor(0).waterFogColor(0).skyColor(0).build())
                .mobSpawnSettings(net.minecraft.world.level.biome.MobSpawnSettings.EMPTY).generationSettings(net.minecraft.world.level.biome.BiomeGenerationSettings.EMPTY).build());
        return registry;
    }
}
