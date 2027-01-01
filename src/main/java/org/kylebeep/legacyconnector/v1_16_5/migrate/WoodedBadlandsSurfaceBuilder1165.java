package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.16's {@code WoodedBadlandsSurfaceBuilder} ({@code SurfaceBuilder.WOODED_BADLANDS}), from its bytecode: the badlands' ground, but grass or coarse
 * dirt on top where it is higher than 86 and twice the surface's thickness, and below the sea level only white terracotta turns to orange.
 */
final class WoodedBadlandsSurfaceBuilder1165 extends BadlandsSurfaceBuilder1165 {
    WoodedBadlandsSurfaceBuilder1165(String name) {
        super(name);
    }

    @Override
    BlockState highGround(int y, int thickness, boolean plainBands) {
        if (y <= 86 + thickness * 2) return null;
        return (plainBands ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState();
    }

    @Override
    boolean turnsOrange(BlockState under) {
        return under == Blocks.WHITE_TERRACOTTA.defaultBlockState();
    }
}
