package org.kylebeep.legacyconnector.v1_18_2.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.kylebeep.legacyconnector.core.worldgen.SeededChunkGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The overworld generator of a world made with a Forge 40 world type ({@code ForgeWorldPreset}; preset written by {@link WorldPresets1182}). Forge 40
 * built the type's generator from the registries and the world seed ({@code createChunkGenerator(registryAccess, seed, settings)}) and saved it with
 * the mod's own codec; 1.21.1 decodes a world preset without a seed. This generator stores the type's registry name alone and builds the mod's
 * generator with each world's seed ({@link SeededChunkGenerator}), so a world saved with it reloads with the same generator, whether or not the mod
 * registered a codec for it. A type that is gone or whose factory throws leaves the world with vanilla's overworld generator (logged): a generator
 * must never throw.
 */
public final class WorldPresetGenerator1182 extends SeededChunkGenerator {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");

    public static final MapCodec<WorldPresetGenerator1182> CODEC = Identifier.CODEC.fieldOf("world_preset")
            .xmap(WorldPresetGenerator1182::new, g -> g.preset);

    /** The biome source's codec: the world type, like the generator's. */
    public static final MapCodec<BiomeSource> SOURCE_CODEC = Identifier.CODEC.fieldOf("world_preset").xmap(
            id -> new WorldPresetGenerator1182(id).biomeSource, s -> ((WorldPresetGenerator1182) ((Source) s).owner()).preset);

    private final Identifier preset;

    public WorldPresetGenerator1182(Identifier preset) {
        super(new Source(SOURCE_CODEC));
        this.preset = preset;
    }

    public Identifier preset() {
        return preset;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    protected String describe() {
        return "1.18 world type " + preset;
    }

    @Override
    protected ChunkGenerator build(long seed) {
        RegistryAccess registries = serverRegistries();
        ChunkGenerator built = buildWith(registries, seed);
        return built != null ? built : vanilla(registries);
    }

    /** The mod's generator for {@code seed}, or null (type gone, factory missing or failing). */
    ChunkGenerator buildWith(RegistryAccess registries, long seed) {
        ForgeWorldPreset1182 type = WorldPresets1182.get(preset);
        if (type == null) {
            LOG.warn("World type {} is not registered by any loaded mod; the world uses the vanilla overworld generator", preset);
            return null;
        }
        try {
            ChunkGenerator built = type.createChunkGenerator(registries, seed, "");
            if (built != null) LOG.info("World type {}: the mod's generator {} for seed {}", preset, built.getClass().getName(), seed);
            else LOG.warn("World type {} made no generator; the world uses the vanilla overworld generator", preset);
            return built;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("World type {} could not build its generator for seed {}; the world uses the vanilla overworld generator", preset, seed, e);
            return null;
        }
    }
}
