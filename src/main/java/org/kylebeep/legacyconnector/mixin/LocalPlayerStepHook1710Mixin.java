package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEdits;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesEdits.Client.PLAYER_STEP}): the head of 1.7.10's {@code EntityPlayerSP.onLivingUpdate}.
 * Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerStepHook1710Mixin {
    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodStep(CallbackInfo ci) {
        if (CoremodSitesEdits.Client.playerSteps((LocalPlayer) (Object) this)) ci.cancel();
    }
}
