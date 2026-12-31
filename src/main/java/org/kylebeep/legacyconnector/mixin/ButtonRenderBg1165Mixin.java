package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.v1_16_5.client.gui.GuiLists1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Focus1192;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Up to 1.19.3 a widget drew its background, then called {@code renderBg(pose, minecraft, mouseX, mouseY)}, then its label; mods override that hook
 * for their own button faces, slider knobs and checkbox marks. 1.21.1 has no such hook: a legacy class's override is called at the same place, before
 * the label ({@link GuiLists1165#widgetBackground}; also SliderRenderBg1165Mixin, CheckboxRenderBg1165Mixin). The background itself was the row of the
 * button texture that {@code getYImage(highlighted)} answered, which mods override as well ({@link Focus1192#ownButtonRow}).
 */
@Mixin(AbstractButton.class)
public abstract class ButtonRenderBg1165Mixin {
    @WrapOperation(method = "renderWidget", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/WidgetSprites;get(ZZ)Lnet/minecraft/resources/ResourceLocation;"))
    private ResourceLocation legacyconnector$ownRow(WidgetSprites sprites, boolean active, boolean highlighted, Operation<ResourceLocation> original) {
        int row = Focus1192.ownButtonRow((AbstractWidget) (Object) this, highlighted);
        return row < 0 ? original.call(sprites, active, highlighted) : original.call(sprites, row != 0, row == 2);
    }

    @Inject(method = "renderWidget", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/AbstractButton;renderString(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/client/gui/Font;I)V"))
    private void legacyconnector$renderBg(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        GuiLists1165.widgetBackground((AbstractWidget) (Object) this, graphics, mouseX, mouseY);
    }
}
