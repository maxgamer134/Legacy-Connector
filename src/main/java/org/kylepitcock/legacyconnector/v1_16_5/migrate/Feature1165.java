package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.kylepitcock.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * The arguments of 1.16's {@code Feature.place(level, generator, random, pos, config)}, read from the {@link FeaturePlaceContext} 1.17 and later pass:
 * a mod's old override is called by the bridge the loader adds (forward/1.16.5/mc-bridges.tsv).
 */
public final class Feature1165 {
    private Feature1165() {}

    public static WorldGenLevel level(FeaturePlaceContext<?> context) {
        return context.level();
    }

    public static ChunkGenerator generator(FeaturePlaceContext<?> context) {
        return context.chunkGenerator();
    }

    public static Random random(FeaturePlaceContext<?> context) {
        return Random1182.random(context.random());
    }

    public static BlockPos origin(FeaturePlaceContext<?> context) {
        return context.origin();
    }

    public static FeatureConfiguration config(FeaturePlaceContext<?> context) {
        return context.config();
    }
}
