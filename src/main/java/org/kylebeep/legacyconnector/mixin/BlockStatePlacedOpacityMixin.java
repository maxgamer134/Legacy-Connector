package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.PlacedOpacity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The game keeps how much light a block takes with its state, asked once without a world. The old light engine asked Forge's
 * {@code getLightOpacity(world, pos)} at the place each time, which blocks answer from their tile entity ({@link PlacedOpacity}).
 */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class BlockStatePlacedOpacityMixin {
    @Inject(method = "getLightBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$askedAtItsPlace(BlockGetter level, BlockPos pos, CallbackInfoReturnable<Integer> cir) {
        var state = (BlockState) (Object) this;
        if (state.getBlock() instanceof PlacedOpacity block && block.mcc$opacityByPlace(state)) {
            cir.setReturnValue(((BlockLightBlockAccess) state.getBlock()).legacyconnector$getLightBlock(state, level, pos));
        }
    }
}
