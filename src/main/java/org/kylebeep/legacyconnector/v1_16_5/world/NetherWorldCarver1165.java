package org.kylebeep.legacyconnector.v1_16_5.world;

import java.util.BitSet;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.material.Fluids;
import org.apache.commons.lang3.mutable.MutableBoolean;

/**
 * 1.16's nether cave on {@link CaveWorldCarver1165}, from its bytecode: fewer and wider caves at any height below 128, five times as high as wide, with
 * lava up to y 31, through the nether's own blocks; water and lava stop them. How a 1.16 dimension's {@code minecraft:nether_cave} carves
 * ({@link Carvers1165}).
 */
public class NetherWorldCarver1165 extends CaveWorldCarver1165 {
    public NetherWorldCarver1165(com.mojang.serialization.Codec<?> legacyCodec) {
        super(legacyCodec, 128);
        replaceableBlocks = new HashSet<>(Carvers1165.defaults(true));
        liquids = Set.of(Fluids.LAVA, Fluids.WATER);
    }

    @Override
    protected int getCaveBound() {
        return 10;
    }

    @Override
    protected float getThickness(Random random) {
        return (random.nextFloat() * 2.0F + random.nextFloat()) * 2.0F;
    }

    @Override
    protected double getYScale() {
        return 5.0;
    }

    @Override
    protected int getCaveY(Random random) {
        return random.nextInt(genHeight);
    }

    @Override
    protected boolean carveBlock(ChunkAccess chunk, Function<BlockPos, Biome> biomes, BitSet carvingMask, Random random, BlockPos.MutableBlockPos pos,
            BlockPos.MutableBlockPos above, BlockPos.MutableBlockPos below, int seaLevel, int chunkX, int chunkZ, int x, int z, int localX, int y, int localZ,
            MutableBoolean reachedSurface) {
        int index = localX | localZ << 4 | y << 8;
        if (carvingMask.get(index)) return false;
        carvingMask.set(index);
        BlockState state = chunk.getBlockState(pos.set(x, y, z));
        if (!canReplaceBlock(state)) return false;
        chunk.setBlockState(pos, (y <= 31 ? Blocks.LAVA : Blocks.CAVE_AIR).defaultBlockState(), false);
        return true;
    }
}
