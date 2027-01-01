package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.kylebeep.legacyconnector.core.FluidProof;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Mod blocks whose material no fluid flowed into up to 1.19.2 ({@link Materials1192#refusesFluid}); a block that holds fluids answers itself, as before.
 * The hosts of 1.7.10 and 1.12.2 blocks answer by their own materials and by what today's blocks of their kind do ({@link FluidProof}).
 */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidMaterial1192Mixin {
    @Shadow
    private boolean canHoldFluid(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        throw new AssertionError();
    }

    @ModifyReturnValue(method = "canHoldFluid", at = @At("RETURN"))
    private boolean legacyconnector$materialRefuses(boolean original, BlockGetter level, BlockPos pos, BlockState state, Fluid fluid) {
        return FluidProof.holds(original, state, fluid, today -> canHoldFluid(level, pos, today, fluid)) && (state.getBlock() instanceof LiquidBlockContainer || !Materials1192.refusesFluid(state));
    }

    @ModifyReturnValue(method = "canPassThroughWall", at = @At("RETURN"))
    private boolean legacyconnector$noWallWhereItFlowsIn(boolean original, Direction direction, BlockGetter level, BlockPos pos, BlockState state, BlockPos toPos,
            BlockState to) {
        return FluidProof.passes(original, direction, level, pos, state, toPos, to, (Fluid) (Object) this, today -> canHoldFluid(level, toPos, today, (Fluid) (Object) this));
    }
}
