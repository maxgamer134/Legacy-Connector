package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.opengl.GlStateManager;
import org.kylebeep.legacyconnector.v1_7_10.client.GuiHold;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** GL state no render type carries (target, scissor, viewport, stencil, masks), clears and reads: the legacy rectangles held back come first. */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GuiHoldGlStateMixin {
    @Inject(method = {"_enableScissorTest", "_disableScissorTest", "_scissorBox", "_viewport", "_glBindFramebuffer", "_glBlitFrameBuffer", "_clear", "_colorMask",
            "_stencilFunc", "_stencilMask", "_stencilOp", "_polygonMode", "_enablePolygonOffset", "_disablePolygonOffset", "_polygonOffset",
            "_enableColorLogicOp", "_disableColorLogicOp", "_logicOp", "_readPixels"}, at = @At("HEAD"))
    private static void legacyconnector$settle(CallbackInfo ci) {
        GuiHold.settle();
    }
}
