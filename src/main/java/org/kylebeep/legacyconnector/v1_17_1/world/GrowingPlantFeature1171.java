package org.kylebeep.legacyconnector.v1_17_1.world;

import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * 1.17's {@code Feature.GROWING_PLANT} ({@code legacyconnector:growing_plant_1171}): a plant that grows one way until its height or the last free block,
 * where its tip goes (cave vines, dripleaf stems). 1.18 replaced it with the block column.
 */
public class GrowingPlantFeature1171 extends Feature<GrowingPlantConfiguration1171> {
    public static final GrowingPlantFeature1171 INSTANCE = new GrowingPlantFeature1171(GrowingPlantConfiguration1171.CODEC);

    public GrowingPlantFeature1171(Codec<GrowingPlantConfiguration1171> codec) {
        super(codec);
    }

    /** A read of {@code Feature.GROWING_PLANT}. */
    public static Feature<GrowingPlantConfiguration1171> growingPlant() {
        return INSTANCE;
    }

    @Override
    public boolean place(FeaturePlaceContext<GrowingPlantConfiguration1171> context) {
        WorldGenLevel level = context.level();
        GrowingPlantConfiguration1171 config = context.config();
        RandomSource random = context.random();
        int height = config.heightDistribution.getRandomValue(random).orElseThrow(IllegalStateException::new).sample(random);
        BlockPos.MutableBlockPos at = context.origin().mutable();
        BlockPos.MutableBlockPos ahead = at.mutable().move(config.direction);
        BlockState next = level.getBlockState(at);
        for (int i = 1; i <= height; i++) {
            BlockState here = next;
            next = level.getBlockState(ahead);
            if (here.isAir() || config.allowWater && here.getFluidState().is(FluidTags.WATER)) {
                if (i == height || !next.isAir()) {
                    level.setBlock(at, config.headProvider.getState(random, at), 2);
                    break;
                }
                level.setBlock(at, config.bodyProvider.getState(random, at), 2);
            }
            ahead.move(config.direction);
            at.move(config.direction);
        }
        return true;
    }
}
