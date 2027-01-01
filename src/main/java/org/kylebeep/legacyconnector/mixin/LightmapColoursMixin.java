package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.LightTexture;
import org.kylebeep.legacyconnector.core.client.LightmapColours;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells {@link LightmapColours} the finished lightmap, after everything that changes its colours. */
@Mixin(LightTexture.class)
public abstract class LightmapColoursMixin implements LightmapColours.Source {
    @Shadow @Final private NativeImage lightPixels;

    @Override
    public NativeImage legacyconnector$lightPixels() {
        return lightPixels;
    }

    @Inject(method = "updateLightTexture", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
    private void legacyconnector$lightmapColours(float partialTicks, CallbackInfo ci) {
        LightmapColours.updated(lightPixels::getPixelRGBA);
    }
}
