package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122b}): 1.12.2 coremods hooked {@code GlStateManager.blendFunc}, {@code tryBlendFuncSeparate},
 * {@code disableBlend} and {@code depthMask}, which every GL state change of the game went through. 1.21's GL state changes go through its own
 * {@code GlStateManager}; the legacy shim's GlStateManager reaches these too (through the emulated GL11 and RenderSystem), so each call is hooked once.
 * A no-op without such a hook.
 */
@CoremodHook
@Mixin(GlStateManager.class)
public abstract class GlStateManagerHookRender1122bMixin {
    @Inject(method = "_blendFunc", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$coremodBlendFunction(int src, int dst, CallbackInfo ci) {
        if (CoremodSitesRender1122b.BLEND_FUNC.listed() && CoremodSitesRender1122b.blendFuncCancelled(src, dst)) ci.cancel();
    }

    @Inject(method = "_blendFuncSeparate", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$coremodBlendFuncSeparate(int src, int dst, int srcAlpha, int dstAlpha, CallbackInfo ci) {
        if (CoremodSitesRender1122b.BLEND_FUNC_SEPARATE.listed() && CoremodSitesRender1122b.blendFuncSeparateCancelled(src, dst, srcAlpha, dstAlpha)) ci.cancel();
    }

    @Inject(method = "_disableBlend", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$coremodDisableBlend(CallbackInfo ci) {
        if (CoremodSitesRender1122b.DISABLE_BLEND.listed() && CoremodSitesRender1122b.disableBlendCancelled()) ci.cancel();
    }

    @ModifyVariable(method = "_depthMask", at = @At("HEAD"), argsOnly = true, require = 0)
    private static boolean legacyconnector$coremodDepthMask(boolean flag) {
        return CoremodSitesRender1122b.DEPTH_MASK.listed() ? CoremodSitesRender1122b.depthMask(flag) : flag;
    }
}
