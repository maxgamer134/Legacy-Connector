package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import org.kylebeep.legacyconnector.client.WorldLastDepth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A legacy handler after the level that clears the depth clears the one it draws against, not the one put back after it ({@link WorldLastDepth}). */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerClearMixin {
    @Inject(method = "_clear", at = @At("HEAD"), require = 0)
    private static void legacyconnector$worldLast(int mask, boolean checkError, CallbackInfo ci) {
        if (RenderSystem.isOnRenderThread()) WorldLastDepth.using();
    }
}
