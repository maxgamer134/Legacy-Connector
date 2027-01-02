package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.NeighbourUpdates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Sand and gravel beside an old mod's write without notifications stay where they are ({@link NeighbourUpdates#heldUp}). */
@Mixin(FallingBlock.class)
public abstract class QuietFallingBlockMixin {
    @Inject(method = "updateShape", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$notTold(BlockState state, Direction side, BlockState beside, LevelAccessor level, BlockPos pos, BlockPos besidePos,
            CallbackInfoReturnable<BlockState> cir) {
        if (NeighbourUpdates.heldUp(level)) cir.setReturnValue(state);
    }
}
