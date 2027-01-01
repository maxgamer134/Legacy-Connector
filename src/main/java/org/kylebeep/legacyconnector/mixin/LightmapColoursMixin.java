package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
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

    @Shadow @Final private DynamicTexture lightTexture;
    @Shadow @Final private ResourceLocation lightTextureLocation;

    @Override
    public int legacyconnector$lightTextureId() {
        return RenderSystem.isOnRenderThread() ? lightTexture.getId() : 0;
    }

    @Override
    public ResourceLocation legacyconnector$lightTextureName() {
        return lightTextureLocation;
    }

    @Override
    public void legacyconnector$uploadLight() {
        if (RenderSystem.isOnRenderThread()) lightTexture.upload();
        else RenderSystem.recordRenderCall(lightTexture::upload);
    }

    @Inject(method = "updateLightTexture", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/texture/DynamicTexture;upload()V"))
    private void legacyconnector$lightmapColours(float partialTicks, CallbackInfo ci) {
        LightmapColours.updated(lightPixels::getPixelRGBA);
    }
}
