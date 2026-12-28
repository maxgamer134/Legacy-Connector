package org.kylebeep.legacyconnector.v1_16_5.world;

import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 1.16 chunk biome containers (loss row 91): a mod's write to the container's array reaches the chunk's section palettes. */
class ChunkBiomeContainer1165Test {
    @BeforeAll
    static void bootstrap() {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    /** A vanilla biome object (the unit tests' built-in registry holds none). */
    private static Biome vanilla(net.minecraft.resources.ResourceKey<Biome> key) {
        return net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME).getOrThrow(key).value();
    }

    @Test
    void arrayWritesReachTheChunk() {
        Biome plains = vanilla(Biomes.PLAINS);
        Biome desert = vanilla(Biomes.DESERT);
        // the unit tests' built-in biome registry holds no biomes: the chunk gets a registry of the two it uses
        net.minecraft.core.MappedRegistry<Biome> registry = new net.minecraft.core.MappedRegistry<>(Registries.BIOME,
                com.mojang.serialization.Lifecycle.stable());
        Registry.register(registry, Biomes.PLAINS, plains);
        Registry.register(registry, Biomes.DESERT, desert);
        ProtoChunk chunk = new ProtoChunk(new ChunkPos(3, -2), UpgradeData.EMPTY, net.minecraft.world.level.LevelHeightAccessor.create(0, 256), registry,
                null);
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> net.minecraft.core.Holder.direct(plains), net.minecraft.world.level.biome.Climate.empty());
        // a proto chunk answers biome reads from the biomes step on
        chunk.setPersistedStatus(net.minecraft.world.level.chunk.status.ChunkStatus.BIOMES);

        ChunkBiomeContainer1165 container = ChunkBiomeContainer1165.of(chunk);
        assertSame(plains, container.getNoiseBiome(1, 20, 2));
        // 1.16: index y << 4 | z << 2 | x; cell (1, 20, 2) is blocks x 4-7, y 80-83, z 8-11 of the chunk
        container.biomes[20 << 4 | 2 << 2 | 1] = desert;
        assertSame(plains, chunk.getNoiseBiome(1, 20, 2).value(), "an array store is not seen until the container is flushed");

        // asked for again (1.16: the same container): the write reaches the section palette first
        assertSame(container, ChunkBiomeContainer1165.of(chunk));
        assertSame(desert, chunk.getNoiseBiome(1, 20, 2).value());
        assertSame(plains, chunk.getNoiseBiome(2, 20, 2).value(), "only the written cell changes");

        // a change made by other means is read again for the cells no mod wrote
        chunk.fillBiomesFromNoise((x, y, z, sampler) -> net.minecraft.core.Holder.direct(desert), net.minecraft.world.level.biome.Climate.empty());
        assertSame(desert, ChunkBiomeContainer1165.of(chunk).getNoiseBiome(0, 0, 0));
    }

    @Test
    void aContainerAModBuildsWritesNothing() {
        Registry<Biome> biomes = Generators1165.builtin().lookupOrThrow(Registries.BIOME);
        ChunkBiomeContainer1165 own = new ChunkBiomeContainer1165(biomes, new Biome[ChunkBiomeContainer1165.BIOMES_SIZE]);
        own.biomes[0] = vanilla(Biomes.DESERT);
        own.flush();
        assertNotSame(null, own.biomes[0]);
    }
}
