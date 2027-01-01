package org.kylebeep.legacyconnector.v1_13_2.world;

import java.util.BitSet;
import java.util.Random;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.CarvingMask;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.carver.CarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarvingContext;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/**
 * 1.13.2's {@code IWorldCarver}, an interface: whether a carving starts in a chunk ({@code func_212246_a}) and the carving itself ({@code func_202522_a}), both over
 * the world and with any feature configuration. 1.14 made it the class {@code WorldCarver}, which works on one chunk. A mod's class that implemented the
 * interface extends this one (the loader's {@code StageInterfaces}); the two methods keep 1.13.2's ids, since no later version has them.
 *
 * <p>1.21.1 asks a carver whether it starts without naming the chunk or the world, so this one always says yes and asks the mod when it is to carve, with the
 * same random numbers in the same order. The world is the region of the running step ({@link Carvers1132#during}).
 */
public abstract class Carver1132<C extends FeatureConfiguration> extends WorldCarver<CarverConfiguration> {
    public Carver1132() {
        super(CarverConfiguration.CODEC.codec());
    }

    /** 1.13.2's {@code shouldCarve(world, random, chunkX, chunkZ, config)}. */
    public abstract boolean func_212246_a(BlockGetter level, Random random, int chunkX, int chunkZ, C config);

    /** 1.13.2's {@code carve(world, random, chunkX, chunkZ, originalX, originalZ, mask, config)}: the first chunk is where the cave starts, the second is carved. */
    public abstract boolean func_202522_a(LevelAccessor level, Random random, int chunkX, int chunkZ, int originalX, int originalZ, BitSet mask, C config);

    @Override
    public final boolean isStartChunk(CarverConfiguration config, RandomSource random) {
        return true;
    }

    @Override
    public final boolean carve(CarvingContext context, CarverConfiguration config, ChunkAccess chunk, Function<BlockPos, Holder<Biome>> biomes,
            RandomSource random, Aquifer aquifer, ChunkPos source, CarvingMask mask) {
        if (chunk.isUpgrading()) return false; // land of an older game: only its new depths are made, and these carvers dig from 0 up
        Carvers1132.Step step = Carvers1132.step(chunk.getPos());
        return step != null && carve(step, config, chunk.getPos(), chunk.getMinBuildHeight(), chunk.getMaxBuildHeight(), Random1182.random(random), source, mask);
    }

    @SuppressWarnings("unchecked")
    final boolean carve(Carvers1132.Step step, CarverConfiguration config, ChunkPos target, int minY, int maxY, Random random, ChunkPos source,
            CarvingMask mask) {
        C own = (C) (config instanceof CarverConfig1132 c ? c.legacy : config);
        LevelAccessor level = step.level();
        if (!func_212246_a(level, random, source.x, source.z, own)) return false;
        BitSet carved = step.carved(mask, target);
        int before = carved.cardinality();
        boolean done = func_202522_a(level, random, source.x, source.z, target.x, target.z, carved, own);
        if (carved.cardinality() != before) Carvers1132.copy(carved, mask, minY, maxY);
        return done;
    }
}
