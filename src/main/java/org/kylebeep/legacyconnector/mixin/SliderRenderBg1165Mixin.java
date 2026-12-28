package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractSliderButton;
import org.kylebeep.legacyconnector.v1_16_5.client.gui.GuiLists1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Up to 1.19.3 a widget drew its background, then called {@code renderBg(pose, minecraft, mouseX, mouseY)}, then its label; mods override that hook
 * for their own button faces, slider knobs and checkbox marks. 1.21.1 has no such hook: a legacy class's override is called at the same place, before
 * the label ({@link GuiLists1165#widgetBackground}; also ButtonRenderBg1165Mixin, CheckboxRenderBg1165Mixin).
 */
@Mixin(AbstractSliderButton.class)
public abstract class SliderRenderBg1165Mixin {
    @Inject(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/AbstractSliderButton;renderScrollingString(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;II)V"))
    private void legacyconnector$renderBg(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        GuiLists1165.widgetBackground((AbstractWidget) (Object) this, graphics, mouseX, mouseY);
    }
}
