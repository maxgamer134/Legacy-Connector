package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.core.glsl.OldTextures;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A deleted texture's name may come back for one of the game's: what {@link OldTextures} knew of it goes with it. */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerOldTexturesMixin {
    @Inject(method = "_deleteTexture", at = @At("HEAD"), require = 0)
    private static void legacyconnector$deleted(int texture, CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()) OldTextures.deleted(texture);
    }

    @Inject(method = "_deleteTextures", at = @At("HEAD"), require = 0)
    private static void legacyconnector$deleted(int[] textures, CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()) for (int t : textures) OldTextures.deleted(t);
    }
}
