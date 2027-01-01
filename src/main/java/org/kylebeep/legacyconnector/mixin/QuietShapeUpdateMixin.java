package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.core.NeighbourUpdates;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A block that an old mod's write without notifications left unsupported stays until it is told, as up to 1.12 ({@link NeighbourUpdates}). */
@Mixin(Block.class)
public abstract class QuietShapeUpdateMixin {
    @Inject(method = "updateOrDestroy(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;II)V",
            at = @At("HEAD"), cancellable = true)
    private static void legacyconnector$notTold(BlockState before, BlockState now, LevelAccessor level, BlockPos pos, int flags, int limit, CallbackInfo ci) {
        if (!NeighbourUpdates.stays(before, now, flags)) return;
        ci.cancel();
        NeighbourUpdates.checkLater(level, pos);
    }
}
