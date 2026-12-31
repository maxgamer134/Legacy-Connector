package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import org.kylebeep.legacyconnector.client.LegacyWaterOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The underwater picture inside a legacy mod's own water, before the fire (1.12.2) or over it (1.7.10), see {@link LegacyWaterOverlay}. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectLegacyWaterMixin {
    @Inject(method = "renderScreenEffect", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isOnFire()Z"))
    private static void legacyconnector$legacyWater(Minecraft minecraft, PoseStack pose, CallbackInfo ci) {
        LegacyWaterOverlay.draw(minecraft.player, pose, false);
    }

    @Inject(method = "renderScreenEffect", at = @At("TAIL"))
    private static void legacyconnector$legacyWaterOverFire(Minecraft minecraft, PoseStack pose, CallbackInfo ci) {
        LegacyWaterOverlay.draw(minecraft.player, pose, true);
    }
}
