package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.OwnLiquid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game's water or lava in a mod's own liquid block ({@link OwnLiquid}): the block moves it, and says where it flows. */
@Mixin(FluidState.class)
public abstract class FluidStateOwnLiquidMixin {
    @Inject(method = "getFlow", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$ownFlow(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Vec3> cir) {
        var state = OwnLiquid.at(level, pos);
        Vec3 flow = state == null ? null : ((OwnLiquid) state.getBlock()).mcc$ownFlow(level, pos, state);
        if (flow != null) cir.setReturnValue(flow);
    }

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$movesItself(Level level, BlockPos pos, CallbackInfo ci) {
        if (OwnLiquid.at(level, pos) != null) ci.cancel();
    }

    @Inject(method = "randomTick", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$burnsItself(Level level, BlockPos pos, RandomSource random, CallbackInfo ci) {
        if (OwnLiquid.at(level, pos) != null) ci.cancel();
    }
}
