package org.kylebeep.legacyconnector.v1_20_1.migrate;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import org.kylebeep.legacyconnector.v1_16_5.world.TreeGround1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Trees1171;
import org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182;

/** Stands in for 1.20.1's {@code AbstractMegaTreeGrower}: a 2x2 patch of saplings grows the mega feature, anything else the normal one. */
public abstract class LegacyMegaTreeGrower extends LegacyTreeGrower {
    @Nullable
    protected ResourceKey<ConfiguredFeature<?, ?>> getConfiguredMegaFeature(RandomSource random) {
        return null;
    }

    @Override
    public boolean growTree(ServerLevel level, ChunkGenerator generator, BlockPos pos, BlockState state, RandomSource random) {
        for (int dx = 0; dx >= -1; dx--) {
            for (int dz = 0; dz >= -1; dz--) {
                // the big tree's answer is the answer (AbstractMegaTreeGrower, 1.16.5 to 1.20.1): four saplings it does not fit on stay saplings
                if (isTwoByTwoSapling(state, level, pos, dx, dz)) return placeMega(level, generator, pos, state, Random1182.random(random), dx, dz);
            }
        }
        return super.growTree(level, generator, pos, state, random);
    }

    public static boolean isTwoByTwoSapling(BlockState state, BlockGetter level, BlockPos pos, int dx, int dz) {
        net.minecraft.world.level.block.Block block = state.getBlock();
        return level.getBlockState(pos.offset(dx, 0, dz)).is(block) && level.getBlockState(pos.offset(dx + 1, 0, dz)).is(block)
                && level.getBlockState(pos.offset(dx, 0, dz + 1)).is(block) && level.getBlockState(pos.offset(dx + 1, 0, dz + 1)).is(block);
    }

    /** The form up to 1.18.2; the one a growing sapling asks, so a grower of any version that overrides its own form is heard. */
    public boolean placeMega(ServerLevel level, ChunkGenerator generator, BlockPos pos, BlockState state, java.util.Random random, int dx, int dz) {
        return placeMega(level, generator, pos, state, Random1182.source(random), dx, dz);
    }

    public boolean placeMega(ServerLevel level, ChunkGenerator generator, BlockPos pos, BlockState state, RandomSource random, int dx, int dz) {
        var feature = this instanceof Trees1171.MegaGrower old ? Trees1171.holder(level, old.getConfiguredMegaFeature(Random1182.random(random)))
                : Trees1171.holder(level, getConfiguredMegaFeature(random));
        if (feature == null) return false;
        var event = net.neoforged.neoforge.event.EventHooks.fireBlockGrowFeature(level, random, pos, feature);
        if (event.isCanceled() || event.getFeature() == null) return false;
        BlockState air = Blocks.AIR.defaultBlockState();
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) level.setBlock(pos.offset(dx + i, 0, dz + j), air, 4);
        if (TreeGround1165.growing(() -> event.getFeature().value().place(level, generator, random, pos.offset(dx, 0, dz)))) return true;
        for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) level.setBlock(pos.offset(dx + i, 0, dz + j), state, 4);
        return false;
    }
}
