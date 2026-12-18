package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import net.minecraft.world.level.block.state.BlockState;

/** 1.16's {@code SurfaceBuilderConfiguration} (MCP {@code ISurfaceBuilderConfig}): the blocks a surface builder lays. See {@link ConfiguredSurfaceBuilder1165}. */
public interface SurfaceBuilderConfiguration1165 {
    BlockState getTopMaterial();

    BlockState getUnderMaterial();
}
