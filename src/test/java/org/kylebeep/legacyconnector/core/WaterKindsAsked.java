package org.kylebeep.legacyconnector.core;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** For tests: what the mixin hands on. */
public final class WaterKindsAsked {
    private WaterKindsAsked() {}

    /** The game's own answer, asked of the game's code. */
    public static boolean flowsInto(BlockState state, Fluid fluid) {
        try {
            var asks = FlowingFluid.class.getDeclaredMethod("canHoldFluid", net.minecraft.world.level.BlockGetter.class, net.minecraft.core.BlockPos.class, BlockState.class, Fluid.class);
            asks.setAccessible(true);
            return (boolean) asks.invoke(Fluids.WATER, net.minecraft.world.level.EmptyBlockGetter.INSTANCE, net.minecraft.core.BlockPos.ZERO, state, fluid);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
