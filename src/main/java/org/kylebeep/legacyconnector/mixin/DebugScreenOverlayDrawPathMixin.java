package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Up to 1.20.1 the F3 screen drew its two text columns through {@code drawGameInformation} / {@code drawSystemInformation}; mods inject at their
 * head to draw the columns themselves (and cancel). 1.21.1 still has both methods but its render lambda collects the lines, posts the debug text
 * event and calls {@code renderLines} itself, so those injections never run. The lambda's two {@code renderLines} calls go through the old methods
 * again, which draw the lines the lambda collected (the event's edits kept): the same picture when nothing injects there.
 */
@Mixin(DebugScreenOverlay.class)
public abstract class DebugScreenOverlayDrawPathMixin {
    @Unique private static final ThreadLocal<List<String>> legacyconnector$lines = new ThreadLocal<>();

    @Shadow protected abstract void drawGameInformation(GuiGraphicsExtractor graphics);

    @Shadow protected abstract void drawSystemInformation(GuiGraphicsExtractor graphics);

    @WrapOperation(method = "lambda$render$2", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;renderLines(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Ljava/util/List;Z)V"),
            require = 0)
    private void legacyconnector$throughOldDrawMethods(DebugScreenOverlay self, GuiGraphicsExtractor graphics, List<String> lines, boolean left,
            Operation<Void> original) {
        legacyconnector$lines.set(lines);
        try {
            if (left) drawGameInformation(graphics);
            else drawSystemInformation(graphics);
        } finally {
            legacyconnector$lines.remove();
        }
    }

    @WrapOperation(method = "drawGameInformation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;collectGameInformationText()Ljava/util/List;"), require = 0)
    private List<String> legacyconnector$gameLines(DebugScreenOverlay self, Operation<List<String>> original) {
        List<String> lines = legacyconnector$lines.get();
        return lines != null ? lines : original.call(self);
    }

    @WrapOperation(method = "drawSystemInformation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/DebugScreenOverlay;collectSystemInformationText()Ljava/util/List;"), require = 0)
    private List<String> legacyconnector$systemLines(DebugScreenOverlay self, Operation<List<String>> original) {
        List<String> lines = legacyconnector$lines.get();
        return lines != null ? lines : original.call(self);
    }
}
