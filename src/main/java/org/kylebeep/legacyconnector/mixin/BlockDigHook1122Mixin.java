package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodClicks1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Coremod hook sites {@code CoremodClicks1122.CLICK} and {@code DIG}: 1.12.2's {@code PlayerControllerMP.clickBlock} and {@code onPlayerDamageBlock}. */
@CoremodHook
@Mixin(MultiPlayerGameMode.class)
public abstract class BlockDigHook1122Mixin {
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBlockClick1122(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        Boolean own = CoremodClicks1122.CLICK.listed() ? CoremodClicks1122.answer(CoremodClicks1122.CLICK, pos, side) : null;
        if (own != null) cir.setReturnValue(own);
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBlockDig1122(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        Boolean own = CoremodClicks1122.DIG.listed() ? CoremodClicks1122.answer(CoremodClicks1122.DIG, pos, side) : null;
        if (own != null) cir.setReturnValue(own);
    }
}
