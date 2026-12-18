package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * Forge 36's {@code ForgeWorldType}: a world type for the create-world screen, made from a chunk generator factory and registered in Forge's world type
 * registry. NeoForge 1.21.1 has no such registry (world presets are data, and a preset's generator must have a codec), so a mod's world type is kept
 * but not offered; the biomes its biome source makes join the overworld through the legacy biome placement ({@code WorldTypeBiomes1165}).
 */
public class ForgeWorldType1165 {
    private final IBasicChunkGeneratorFactory factory;

    private static final java.util.List<ForgeWorldType1165> ALL = new java.util.concurrent.CopyOnWriteArrayList<>();

    public ForgeWorldType1165(IBasicChunkGeneratorFactory factory) {
        this.factory = factory;
        ALL.add(this);
        org.kylepitcock.legacyconnector.v1_16_5.world.WorldTypeBiomes1165.install();
    }

    /** Every world type mods made. */
    public static java.util.List<ForgeWorldType1165> all() {
        return ALL;
    }

    public IBasicChunkGeneratorFactory factory() {
        return factory;
    }

    /** Forge 36's {@code createChunkGenerator(biomes, settings, seed, generatorSettings)}: the factory's generator; a world type may override it. */
    public ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed, String generatorSettings) {
        return factory == null ? null : factory.createChunkGenerator(biomes, settings, seed);
    }

    public String getTranslationKey() {
        return "generator.legacyconnector.forge_world_type";
    }

    /** Forge 36's {@code ForgeWorldType.IBasicChunkGeneratorFactory}. */
    @FunctionalInterface
    public interface IBasicChunkGeneratorFactory {
        ChunkGenerator createChunkGenerator(Registry<Biome> biomes, Registry<NoiseGeneratorSettings> settings, long seed);
    }
}
