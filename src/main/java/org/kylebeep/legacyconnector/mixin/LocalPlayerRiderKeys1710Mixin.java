package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.kylebeep.legacyconnector.client.OldMobView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A rider steers a 1.7.10 mod's vehicle while that mod looks from a camera entity of its own ({@link OldMobView#ridersKeysCount}). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerRiderKeys1710Mixin {
    @ModifyExpressionValue(method = "serverAiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isControlledCamera()Z"))
    private boolean legacyconnector$ridersKeys(boolean own) {
        return own || OldMobView.ridersKeysCount((LocalPlayer) (Object) this, Minecraft.getInstance().getCameraEntity());
    }
}
