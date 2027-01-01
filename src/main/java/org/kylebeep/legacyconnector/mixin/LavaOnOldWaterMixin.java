package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.LavaFluid;
import org.kylebeep.legacyconnector.core.LavaOnOldWater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lava that flows down on a 1.7.10 or 1.12.2 block of the water material makes stone of it ({@link LavaOnOldWater}); the game does so for its own water block. */
@Mixin(LavaFluid.class)
public abstract class LavaOnOldWaterMixin {
    @Inject(method = "spreadTo", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$stoneBelow(LevelAccessor level, BlockPos pos, BlockState there, Direction direction, FluidState lava, CallbackInfo ci) {
        if (direction == Direction.DOWN && LavaOnOldWater.hardensBelow(level, pos, there)) ci.cancel();
    }
}
