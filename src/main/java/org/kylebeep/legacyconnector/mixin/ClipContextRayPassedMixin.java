package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.core.RayPassed;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A ray of the game's asks a legacy block with a rule of its own whether it meets it, as {@code World.rayTraceBlocks} did ({@link RayPassed}). */
@Mixin(ClipContext.class)
public abstract class ClipContextRayPassedMixin {
    @Shadow
    @Final
    private ClipContext.Fluid fluid;

    @Inject(method = "getBlockShape", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$passed(BlockState state, BlockGetter level, BlockPos pos, CallbackInfoReturnable<VoxelShape> cir) {
        if (RayPassed.passed(state, fluid != ClipContext.Fluid.NONE)) cir.setReturnValue(Shapes.empty());
    }
}
