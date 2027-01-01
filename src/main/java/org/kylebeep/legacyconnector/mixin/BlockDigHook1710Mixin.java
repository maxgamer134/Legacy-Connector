package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites {@code CoremodSitesClient.BLOCK_CLICK}, {@code BLOCK_LEFT} and {@code DIG_PROGRESS}: 1.7.10's {@code PlayerControllerMP.clickBlock},
 * {@code resetBlockRemoving} and the block's hardness in {@code clickBlock} and {@code onPlayerDamageBlock}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(MultiPlayerGameMode.class)
public abstract class BlockDigHook1710Mixin {
    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBlockClick(BlockPos pos, Direction side, CallbackInfoReturnable<Boolean> cir) {
        // true: the arm swings, as it did after every click of 1.7.10
        if (CoremodSitesClient.BLOCK_CLICK.listed() && CoremodSitesClient.clickEnds(pos, side)) cir.setReturnValue(true);
    }

    @Inject(method = "stopDestroyBlock", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBlockLeft(CallbackInfo ci) {
        if (CoremodSitesClient.BLOCK_LEFT.listed() && CoremodSitesClient.diggingStays()) ci.cancel();
    }

    @WrapOperation(method = {"lambda$startDestroyBlock$1", "continueDestroyBlock"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;getDestroyProgress(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)F"),
            require = 0)
    private float legacyconnector$coremodDigProgress(BlockState state, Player player, BlockGetter level, BlockPos pos, Operation<Float> original,
            @Local(argsOnly = true) Direction side) {
        float own = original.call(state, player, level, pos);
        return CoremodSitesClient.DIG_PROGRESS.listed() ? CoremodSitesClient.digProgress(own, pos, side) : own;
    }
}
