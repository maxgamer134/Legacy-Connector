package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableMap;
import java.util.Comparator;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.synth.PerlinNoise;

/**
 * 1.16's {@code NetherCappedSurfaceBuilder} ({@code ValleySurfaceBuilder}): the base of the soul sand valley and basalt delta builders, which mods
 * extend for their own nether biomes. The subclass names its floor, ceiling and patch blocks; this lays them on every floor and under every ceiling
 * of the column (y 0 to 127), each block where its own noise is highest, as 1.16 did. It runs through the layer's surface rule like every 1.16
 * builder ({@link SurfaceBuilder1165}).
 */
public abstract class NetherCappedSurfaceBuilder1165 extends SurfaceBuilder1165 {
    private long seed;
    private Map<BlockState, PerlinNoise> floorNoises = ImmutableMap.of();
    private Map<BlockState, PerlinNoise> ceilingNoises = ImmutableMap.of();
    private PerlinNoise patchNoise;

    protected NetherCappedSurfaceBuilder1165(com.mojang.serialization.Codec<?> codec) {
        super(codec);
    }

    @Override
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed, SurfaceBuilderConfiguration1165 config) {
        // it lays its own blocks, never the configured ones
        apply(random, chunk, biome, x, z, height, noise, defaultBlock, defaultFluid, seaLevel, seed, config instanceof SurfaceBuilderConfig1165 c ? c : null);
    }

    /** 1.16 {@code apply(...)} with the base configuration type (the method a 1.16 subclass's override and {@code super} call name). */
    @Override
    public void apply(Random random, ChunkAccess chunk, Biome biome, int x, int z, int height, double noise, BlockState defaultBlock,
            BlockState defaultFluid, int seaLevel, long seed, SurfaceBuilderConfig1165 config) {
        if (patchNoise == null || floorNoises.isEmpty() || ceilingNoises.isEmpty()) initNoise(seed);
        int patchLevel = seaLevel + 1;
        int lx = x & 15;
        int lz = z & 15;
        int ceilingDepth = (int) (noise / 3.0D + 3.0D + random.nextDouble() * 0.25D);
        int floorDepth = (int) (noise / 3.0D + 3.0D + random.nextDouble() * 0.25D);
        boolean patch = patchNoise.getValue(x * 0.03125D, 109.0D, z * 0.03125D) * 75.0D + random.nextDouble() > 0.0D;
        BlockState ceiling = highest(ceilingNoises, x, seaLevel, z);
        BlockState floor = highest(floorNoises, x, seaLevel, z);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState above = chunk.getBlockState(pos.set(lx, 128, lz));
        for (int y = 127; y >= 0; --y) {
            pos.set(lx, y, lz);
            BlockState state = chunk.getBlockState(pos);
            if (above.is(defaultBlock.getBlock()) && (state.isAir() || state == defaultFluid)) {
                for (int i = 0; i < ceilingDepth; ++i) {
                    pos.move(Direction.UP);
                    if (!chunk.getBlockState(pos).is(defaultBlock.getBlock())) break;
                    chunk.setBlockState(pos, ceiling, false);
                }
                pos.set(lx, y, lz);
            }
            if ((above.isAir() || above == defaultFluid) && state.is(defaultBlock.getBlock())) {
                for (int i = 0; i < floorDepth && chunk.getBlockState(pos).is(defaultBlock.getBlock()); ++i) {
                    chunk.setBlockState(pos, patch && y >= patchLevel - 4 && y <= patchLevel + 1 ? getPatchBlockState() : floor, false);
                    pos.move(Direction.DOWN);
                }
            }
            above = state;
        }
    }

    @Override
    public synchronized void initNoise(long seed) {
        if (this.seed != seed || patchNoise == null || floorNoises.isEmpty() || ceilingNoises.isEmpty()) {
            floorNoises = noises(getFloorBlockStates(), seed);
            ceilingNoises = noises(getCeilingBlockStates(), seed + floorNoises.size());
            patchNoise = PerlinNoise.create(new WorldgenRandom(new LegacyRandomSource(seed + floorNoises.size() + ceilingNoises.size())), java.util.List.of(0));
        }
        this.seed = seed;
    }

    private static Map<BlockState, PerlinNoise> noises(ImmutableList<BlockState> states, long seed) {
        ImmutableMap.Builder<BlockState, PerlinNoise> builder = ImmutableMap.builder();
        for (BlockState state : states) {
            builder.put(state, PerlinNoise.create(new WorldgenRandom(new LegacyRandomSource(seed)), java.util.List.of(-4)));
            ++seed;
        }
        return builder.buildKeepingLast();
    }

    private static BlockState highest(Map<BlockState, PerlinNoise> noises, int x, int y, int z) {
        return noises.entrySet().stream().max(Comparator.comparingDouble(e -> e.getValue().getValue(x, y, z))).map(Map.Entry::getKey).orElseThrow();
    }

    /** 1.16 {@code getFloorBlockStates()}. */
    protected abstract ImmutableList<BlockState> getFloorBlockStates();

    /** 1.16 {@code getCeilingBlockStates()}. */
    protected abstract ImmutableList<BlockState> getCeilingBlockStates();

    /** 1.16 {@code getPatchBlockState()}. */
    protected abstract BlockState getPatchBlockState();
}
