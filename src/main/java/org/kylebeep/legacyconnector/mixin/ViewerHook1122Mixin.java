package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesViewer1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Coremod hook places of a player who looks through another entity ({@link CoremodSitesViewer1122#FOLLOWS}, {@link CoremodSitesViewer1122#SHOWN}). No-ops without such hooks. */
@CoremodHook
@Mixin(ServerPlayer.class)
public abstract class ViewerHook1122Mixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;absMoveTo(DDDFF)V"), require = 0)
    private void legacyconnector$coremodFollows(ServerPlayer player, double x, double y, double z, float yaw, float pitch, Operation<Void> original) {
        if (!CoremodSitesViewer1122.FOLLOWS.listed() || !CoremodSitesViewer1122.follows(player, x, y, z, yaw, pitch)) original.call(player, x, y, z, yaw, pitch);
    }

    @Inject(method = "broadcastToPlayer", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodShown(ServerPlayer to, CallbackInfoReturnable<Boolean> cir) {
        Boolean shown = CoremodSitesViewer1122.SHOWN.listed() ? CoremodSitesViewer1122.shown((ServerPlayer) (Object) this, to) : null;
        if (shown != null) cir.setReturnValue(shown);
    }
}
