package org.kylebeep.legacyconnector.core.worldgen;

import com.mojang.serialization.Codec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

/**
 * A feature of the layer that runs old mods' generators. It is safe on several threads: each old mod's code takes that mod's own turn inside
 * ({@code LegacyModLocks}). A mod that decorates chunks in parallel judges a feature by its code, finds the old mods' static state behind these and puts
 * one lock of its own around every placement, wrapped around {@link Feature}'s method. Then all old mods wait for each other, and a thread that holds an
 * old mod's turn and places a feature under that lock waits for one that holds the lock and wants the turn. The placement here is the game's own code,
 * declared again so that nothing stands around it.
 */
public abstract class OwnTurnFeature<C extends FeatureConfiguration> extends Feature<C> {
    protected OwnTurnFeature(Codec<C> codec) {
        super(codec);
    }

    @Override
    public final boolean place(C config, WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        return level.ensureCanWrite(origin) && place(new FeaturePlaceContext<>(Optional.empty(), level, generator, random, origin, config));
    }
}
