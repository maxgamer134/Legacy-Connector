package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.kylebeep.legacyconnector.client.SecondWorldView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Diagnostics of a whole second view (client/SecondWorldView): the matrices each batch of the frame is drawn with. Free outside such a frame. */
@Mixin(MultiBufferSource.BufferSource.class)
public abstract class SecondViewFlushProbeMixin {
    @Inject(method = "endBatch(Lnet/minecraft/client/renderer/rendertype/RenderType;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$secondViewFlush(RenderType type, CallbackInfo ci) {
        if (SecondWorldView.drawingWholeView()) SecondWorldView.probeFlush(type);
    }
}
