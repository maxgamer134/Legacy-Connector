package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_6_4.bridge.BlockWriteHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Every block write of the world asks the hooks a 1.0 or 1.1 mod wrote into its copy of the game's World ({@link BlockWriteHooks}); no event covers them all. */
@Mixin(Level.class)
public abstract class LevelBlockWriteHooksMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$oldBlockHooks(BlockPos pos, BlockState state, int flags, int limit, CallbackInfoReturnable<Boolean> callback) {
        if (!BlockWriteHooks.any()) return;
        Boolean result = BlockWriteHooks.write((Level) (Object) this, pos, state, flags, limit);
        if (result != null) callback.setReturnValue(result);
    }
}
