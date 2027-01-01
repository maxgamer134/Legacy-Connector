package org.kylebeep.legacyconnector.v1_7_10.adapter;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.worldgen.InPlaceStructureGuard;

/** A host of a legacy block with tile entities, plain ({@link LegacyEntityBlockAdapter}) or a track ({@link LegacyEntityRailBlockAdapter}). */
public interface LegacyEntityHost extends LegacyBlockAdapter, EntityBlock, InPlaceStructureGuard.TakenBack {
    @Override
    default void mcc$takenBack(WorldGenRegion region, BlockPos pos, BlockState state) {
        mcc$core().takenBack(region, pos, state);
    }

    @Override
    default boolean mcc$holdsTileEntity(BlockState state) {
        return mcc$core().holdsTileEntity(state);
    }
}
