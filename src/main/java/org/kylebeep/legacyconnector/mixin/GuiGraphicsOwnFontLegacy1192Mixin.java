package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.v1_19_2.migrate.OwnFonts1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A text drawn with a mod's font that has its own 1.19.2 {@code draw} or {@code drawShadow} goes through that method; every other font draws as in 1.21.1. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsOwnFontLegacy1192Mixin {
    @WrapOperation(method = "drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;FFIZ)I", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawInBatch(Ljava/lang/String;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;IIZ)I"))
    private int legacyconnector$ownString(Font font, String text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            Font.DisplayMode mode, int background, int light, boolean bidirectional, Operation<Integer> original) {
        Integer own = OwnFonts1192.ofGraphics((GuiGraphicsExtractor) (Object) this, font, String.class, text, x, y, color, shadow);
        return own != null ? own : original.call(font, text, x, y, color, shadow, matrix, buffers, mode, background, light, bidirectional);
    }

    @WrapOperation(method = "drawString(Lnet/minecraft/client/gui/Font;Lnet/minecraft/util/FormattedCharSequence;FFIZ)I", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Font;drawInBatch(Lnet/minecraft/util/FormattedCharSequence;FFIZLorg/joml/Matrix4f;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/gui/Font$DisplayMode;II)I"))
    private int legacyconnector$ownSequence(Font font, FormattedCharSequence text, float x, float y, int color, boolean shadow, Matrix4f matrix, MultiBufferSource buffers,
            Font.DisplayMode mode, int background, int light, Operation<Integer> original) {
        Integer own = OwnFonts1192.ofGraphics((GuiGraphicsExtractor) (Object) this, font, FormattedCharSequence.class, text, x, y, color, shadow);
        return own != null ? own : original.call(font, text, x, y, color, shadow, matrix, buffers, mode, background, light);
    }
}
