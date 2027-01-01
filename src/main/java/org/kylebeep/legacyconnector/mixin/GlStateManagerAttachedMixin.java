package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.core.glsl.ReadWhileDrawn;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Which textures are part of a framebuffer, the game's and the old mods': {@link ReadWhileDrawn} has to look at no other. */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerAttachedMixin {
    @Inject(method = "_glFramebufferTexture2D", at = @At("HEAD"), require = 0)
    private static void legacyconnector$attached(int target, int attachment, int textureTarget, int texture, int level, CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()) ReadWhileDrawn.attached(attachment, texture);
    }
}
