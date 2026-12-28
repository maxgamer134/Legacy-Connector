package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.kylebeep.legacyconnector.v1_7_10.client.GuiHold;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Anything the game draws in a screen comes after the legacy rectangles held back ({@link GuiHold}). */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiHoldGuiGraphicsMixin {
    @Inject(method = {"flush", "innerBlit(Lnet/minecraft/resources/Identifier;IIIIIFFFF)V",
            "innerBlit(Lnet/minecraft/resources/Identifier;IIIIIFFFFFFFF)V", "fill(Lnet/minecraft/client/renderer/rendertype/RenderType;IIIIII)V",
            "fillGradient(Lnet/minecraft/client/renderer/rendertype/RenderType;IIIIIII)V"}, at = @At("HEAD"))
    private void legacyconnector$settle(CallbackInfo ci) {
        GuiHold.settle();
    }

    /** Whoever asks for the buffers is about to draw into them. */
    @Inject(method = "bufferSource", at = @At("HEAD"))
    private void legacyconnector$settleBuffers(CallbackInfoReturnable<?> cir) {
        GuiHold.settle();
    }
}
