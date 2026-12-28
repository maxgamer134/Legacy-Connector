package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;

/**
 * The generator a dimension a legacy mod made in code is written with ({@link CodeDimensions}; {@code legacyconnector:code_dimension}). The legacy
 * dimension's generator was made from the world seed, which a data file cannot hold, so the file names the source that made it and the dimension,
 * and this generator runs that source again for each world's seed ({@link CodeDimensions#generator}) and forwards to the dimension's generator from
 * it ({@link SeededChunkGenerator}). Without it (the mod is gone, the source fails) the dimension gets vanilla's overworld generator, logged.
 */
public final class CodeDimensionGenerator extends SeededChunkGenerator {
    public static final MapCodec<CodeDimensionGenerator> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("source").forGetter(g -> g.source),
            Identifier.CODEC.fieldOf("dimension").forGetter(g -> g.dimension))
            .apply(i, CodeDimensionGenerator::new));

    /** The biome source's codec: the same two fields. */
    public static final MapCodec<BiomeSource> SOURCE_CODEC = CODEC.xmap(g -> g.biomeSource, s -> (CodeDimensionGenerator) ((Source) s).owner());

    private final String source;
    private final Identifier dimension;

    public CodeDimensionGenerator(String source, Identifier dimension) {
        super(new Source(SOURCE_CODEC));
        this.source = source;
        this.dimension = dimension;
    }

    public String source() {
        return source;
    }

    public Identifier dimension() {
        return dimension;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    protected String describe() {
        return source + " dimension " + dimension;
    }

    @Override
    protected ChunkGenerator build(long seed) {
        if (CodeDimensions.awaitsLevel(source, dimension)) return null;   // asked again once the level is being made
        var registries = serverRegistries();
        ChunkGenerator built = CodeDimensions.generator(source, dimension, seed, registries);
        return built != null ? built : vanilla(registries);
    }
}
