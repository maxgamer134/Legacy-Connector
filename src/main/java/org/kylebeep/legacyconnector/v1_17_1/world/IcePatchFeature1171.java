package org.kylebeep.legacyconnector.v1_17_1.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.DiskFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration;

/**
 * {@code Feature.ICE_PATCH} of 1.14 to 1.18.2 ({@code legacyconnector:ice_patch_1171}): a disk at the first block below that is not air, which has to be a
 * snow block. 1.19 made it a disk behind a block check in its placement.
 */
public final class IcePatchFeature1171 extends DiskFeature {
    public static final IcePatchFeature1171 INSTANCE = new IcePatchFeature1171();

    private IcePatchFeature1171() {
        super(DiskConfiguration.CODEC);
    }

    /** A read of {@code Feature.ICE_PATCH}. */
    public static Feature<DiskConfiguration> field(String name) {
        return INSTANCE;
    }

    @Override
    public boolean place(FeaturePlaceContext<DiskConfiguration> context) {
        BlockPos pos = context.origin();
        while (context.level().isEmptyBlock(pos) && pos.getY() > context.level().getMinY() + 2) pos = pos.below();
        if (!context.level().getBlockState(pos).is(Blocks.SNOW_BLOCK)) return false;
        return super.place(new FeaturePlaceContext<>(context.topFeature(), context.level(), context.chunkGenerator(), context.random(), pos, context.config()));
    }
}
