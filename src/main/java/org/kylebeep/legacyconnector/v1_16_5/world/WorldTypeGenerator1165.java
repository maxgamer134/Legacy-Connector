package org.kylebeep.legacyconnector.v1_16_5.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.kylebeep.legacyconnector.core.worldgen.SeededChunkGenerator;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ForgeWorldType1165;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The overworld generator of a world made with a Forge 36 world type ({@code ForgeWorldType}; preset written by {@link WorldTypePresets1165}). 1.16
 * built the type's generator from the world seed ({@code createChunkGenerator(biomes, settings, seed)}: Biomes O' Plenty's and TerraForged's biome
 * layers are seeded from it), but 1.21.1 decodes a world preset without a seed. This generator decodes from the type's id alone and builds the mod's
 * generator in {@link #createState}, the first call that carries the world's seed (one per seed, kept), then forwards every generator method to it, so
 * each world of the type gets its own seeded layout. Its biome source forwards to the mod generator's.
 * <p>
 * Before {@code createState} (the server asks a few heights while it builds the level) the generator of the running server's world seed answers. A type
 * that is gone or whose factory throws leaves the world with vanilla's overworld generator (logged once): a generator must never throw.
 * <p>
 * A type that makes the world settings itself ({@code createSettings}) may bring its own nether, end or further dimensions: their generators are this
 * class too, with the {@code dimension} they stand for ({@link WorldTypeDimensions1165}).
 * <p>
 * A world made since 1.16's own terrain came to the layer carries {@code terrain_1165: true} (the presets write it): its 1.16 noise generator runs
 * 1.16's terrain steps and its 1.16 overworld biome source 1.16's biome layers ({@link NoiseGenerator1165#forWorldType}). A world saved without it
 * (made before) keeps the 1.21.1 terrain it was generated with, so its new chunks meet its old ones without seams.
 */
public final class WorldTypeGenerator1165 extends SeededChunkGenerator {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.16.5");

    public static final MapCodec<WorldTypeGenerator1165> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("world_type").forGetter(g -> g.worldType),
            Codec.BOOL.optionalFieldOf("terrain_1165", false).forGetter(g -> g.terrain1165),
            ResourceLocation.CODEC.optionalFieldOf("dimension").forGetter(g -> Optional.ofNullable(g.dimension)))
            .apply(i, (type, terrain, dimension) -> new WorldTypeGenerator1165(type, terrain, dimension.orElse(null))));

    /** The biome source's codec: the world type and the dimension, like the generator's. */
    public static final MapCodec<BiomeSource> SOURCE_CODEC = RecordCodecBuilder.<WorldTypeGenerator1165>mapCodec(i -> i.group(
            ResourceLocation.CODEC.fieldOf("world_type").forGetter(g -> g.worldType),
            ResourceLocation.CODEC.optionalFieldOf("dimension").forGetter(g -> Optional.ofNullable(g.dimension)))
            .apply(i, (type, dimension) -> new WorldTypeGenerator1165(type, false, dimension.orElse(null))))
            .xmap(WorldTypeGenerator1165::getBiomeSourceOfConstruction, s -> (WorldTypeGenerator1165) ((Source) s).owner());

    private final ResourceLocation worldType;
    /** Whether the world runs 1.16's terrain (see the class comment). */
    private final boolean terrain1165;
    /** The dimension of the type's own settings this generator is for; null: the overworld. */
    private final ResourceLocation dimension;

    public WorldTypeGenerator1165(ResourceLocation worldType) {
        this(worldType, false);
    }

    public WorldTypeGenerator1165(ResourceLocation worldType, boolean terrain1165) {
        this(worldType, terrain1165, null);
    }

    public WorldTypeGenerator1165(ResourceLocation worldType, boolean terrain1165, ResourceLocation dimension) {
        super(new Source(SOURCE_CODEC));
        this.dimension = dimension;
        this.worldType = worldType;
        this.terrain1165 = terrain1165;
    }

    /** Whether the world runs 1.16's terrain. */
    public boolean terrain1165() {
        return terrain1165;
    }

    public ResourceLocation worldType() {
        return worldType;
    }

    /** The dimension of the type's own settings, or null for the overworld. */
    public ResourceLocation dimension() {
        return dimension;
    }

    /** The forwarding source the generator was made with (not the built generator's). */
    BiomeSource getBiomeSourceOfConstruction() {
        return biomeSource;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    protected String describe() {
        return "1.16 world type " + worldType + (dimension == null ? "" : " (" + dimension + ")");
    }

    @Override
    protected ChunkGenerator build(long seed) {
        RegistryAccess registries = serverRegistries();
        if (dimension != null) {
            ChunkGenerator own = WorldTypeDimensions1165.generator(worldType, dimension, registries, seed);
            return own != null ? own : vanilla(registries);
        }
        ChunkGenerator built = null;
        Object type = Registries1165.worldType(worldType);
        if (registries != null && type instanceof ForgeWorldType1165 forge) {
            try {
                Registry<Biome> biomes = registries.registryOrThrow(Registries.BIOME);
                Registry<NoiseGeneratorSettings> settings = registries.registryOrThrow(Registries.NOISE_SETTINGS);
                // Forge made the world from the type's settings: a type that makes them itself decides its overworld there
                built = WorldTypeDimensions1165.overworld(worldType, forge, registries, seed);
                if (built == null) built = forge.createChunkGenerator(biomes, settings, seed, "");
                if (built != null) LOG.info("World type {}: the mod's generator {} for seed {}", worldType, built.getClass().getName(), seed);
            } catch (RuntimeException | LinkageError e) {
                LOG.error("World type {} could not build its generator for seed {}; the world uses the vanilla overworld generator", worldType, seed, e);
            }
        } else {
            LOG.warn("World type {} {}; the world uses the vanilla overworld generator", worldType,
                    registries == null ? "was asked for a generator without a server" : "is not registered by any loaded mod");
        }
        if (built == null) return vanilla(registries);
        return withMarker(worldType, built, seed, terrain1165);
    }

    /** The generator a world type's built generator runs as: in front of it 1.16's terrain when the world carries the marker. */
    static ChunkGenerator withMarker(ResourceLocation worldType, ChunkGenerator built, long seed, boolean terrain1165) {
        if (!terrain1165) return built;
        try {
            ChunkGenerator hosted = NoiseGenerator1165.forWorldType(built, seed);
            if (hosted != built) LOG.info("World type {}: 1.16 terrain for {}", worldType, built.getClass().getName());
            return hosted;
        } catch (RuntimeException | LinkageError e) {
            LOG.error("World type {}: 1.16 terrain could not be set up; the mod's generator runs as built", worldType, e);
            return built;
        }
    }
}
