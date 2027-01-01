package org.kylebeep.legacyconnector.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesMore1122;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Coremod hook sites (generic, {@code CoremodSitesMore1122.RAINS}, {@code BLOCK_CHANGING}, {@code BLOCK_CHANGED}): 1.12.2 coremods answer the biome part of {@code World.isRainingAt} (after the sky and height checks) and call a hook last thing in {@code World.setBlockState}. A no-op without such a hook.
 * <p>Priority 1100: a legacy mod overwrites {@code isRainingAt} (priority 1000), and Mixin refuses an injector of the same priority into it, which stops the game.
 */
@CoremodHook
@Mixin(value = Level.class, priority = 1100)
public abstract class LevelHook1122Mixin {
    @Inject(method = "isRainingAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"),
            cancellable = true, require = 0)
    private void legacyconnector$coremodRainsInBiome(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesMore1122.RAINS.listed()) return;
        Level level = (Level) (Object) this;
        Boolean answer = CoremodSitesMore1122.worldRule(CoremodSitesMore1122.RAINS, level, pos, null);
        // returning here skips the method's last instruction, so the hooks placed there (CoremodSites1122.RAINING_AT) get the answer now
        if (answer != null) cir.setReturnValue(CoremodSites1122.raining(level, pos, answer));
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodBlockChanging(BlockPos pos, BlockState state, int flags, int recursion, CallbackInfoReturnable<Boolean> cir) {
        if (CoremodSitesMore1122.BLOCK_CHANGING.listed()) CoremodSitesMore1122.blockChanging((Level) (Object) this, pos, state, flags);
    }

    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"), cancellable = true, require = 0)
    private void legacyconnector$coremodBlockChanged(BlockPos pos, BlockState state, int flags, int recursion, CallbackInfoReturnable<Boolean> cir) {
        if ((CoremodSitesMore1122.BLOCK_CHANGED.listed() || CoremodSitesMore1122.BLOCK_CHANGED_ANSWER.listed()) && cir.getReturnValueZ()
                && !CoremodSitesMore1122.blockChanged((Level) (Object) this, pos, state, flags)) cir.setReturnValue(false);
    }
}
