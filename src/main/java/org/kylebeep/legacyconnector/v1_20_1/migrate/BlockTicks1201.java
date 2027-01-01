package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** {@code BlockBehaviour.randomTick} of 1.14.4 to 1.20.1: a block that asks for random ticks and writes only {@code tick} is ticked by them. */
public final class BlockTicks1201 {
    private BlockTicks1201() {}

    public static void randomTick(Object block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (state.getBlock() == block) state.tick(level, pos, random);
        // the base of a stair, asked with the stair's state
        else if (block instanceof Block own) StairCalls1201.tick(own, state, level, pos, random);
    }

    /** {@code MagmaBlock.randomTick} of 1.13.2 to 1.19.4 (1.20.1 has none): it fizzes and smokes, not its {@code tick}, when the block itself holds water. */
    public static void magmaRandomTick(Object block, BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getFluidState(pos).is(FluidTags.WATER)) return;
        level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 2.6F + (level.random.nextFloat() - level.random.nextFloat()) * 0.8F);
        BlockPos above = pos.above();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, above.getX() + 0.5, above.getY() + 0.25, above.getZ() + 0.5, 8, 0.5, 0.25, 0.5, 0.0);
    }
}
