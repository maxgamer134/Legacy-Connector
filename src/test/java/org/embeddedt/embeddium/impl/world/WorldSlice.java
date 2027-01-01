package org.embeddedt.embeddium.impl.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;

/** Stand-in for Embeddium's class of this name (1.0.15): a view whose level is the field {@code world}. */
public class WorldSlice implements BlockAndTintGetter {
    public final BlockAndTintGetter world;

    public WorldSlice(BlockAndTintGetter world) {
        this.world = world;
    }

    @Override public float getShade(Direction side, boolean shade) { return 1; }
    @Override public LevelLightEngine getLightEngine() { return null; }
    @Override public int getBlockTint(BlockPos pos, ColorResolver colour) { return 0; }
    @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public BlockState getBlockState(BlockPos pos) { return null; }
    @Override public FluidState getFluidState(BlockPos pos) { return null; }
    @Override public int getBrightness(net.minecraft.world.level.LightLayer layer, BlockPos pos) { return 0; }
    @Override public int getHeight() { return 0; }
    @Override public int getMinBuildHeight() { return 0; }
}
