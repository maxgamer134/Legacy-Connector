package org.kylepitcock.legacyconnector.v1_17_1.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;

/** 1.16/1.17's {@code DecorationContext}: what a decorator may ask about the chunk being decorated, read from 1.21.1's placement context. */
public class DecorationContext1171 {
    private final PlacementContext context;
    /** 1.16/1.17's fields (mods read them through access transformers). */
    public final WorldGenLevel level;
    public final net.minecraft.world.level.chunk.ChunkGenerator generator;

    public DecorationContext1171(PlacementContext context) {
        this.context = context;
        this.level = context.getLevel();
        this.generator = context.generator();
    }

    public int getHeight(Heightmap.Types type, int x, int z) {
        return context.getHeight(type, x, z);
    }

    public BlockState getBlockState(BlockPos pos) {
        return context.getBlockState(pos);
    }

    public int getMinBuildHeight() {
        return context.getMinGenY();
    }

    public int getGenDepth() {
        return context.getGenDepth();
    }

    public int getSeaLevel() {
        return context.getLevel().getSeaLevel();
    }

    public WorldGenLevel getLevel() {
        return context.getLevel();
    }
}
