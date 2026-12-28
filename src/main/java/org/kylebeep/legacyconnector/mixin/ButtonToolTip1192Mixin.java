package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192Widgets;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.19.2's {@code Button.renderButton} and {@code ImageButton.renderButton} called {@code renderToolTip(pose, mouseX, mouseY)} after drawing a hovered
 * or focused button; 1.21.1 has no such method. A translated button that overrides it gets that call here, at the end of the 1.21.1 drawing
 * ({@code AbstractButton.renderWidget}, which Button inherits, and {@code ImageButton.renderWidget}, which does not call it).
 * {@link Gui1192Widgets#afterButtonDrawn} returns at once for buttons without such an override.
 */
@Mixin({AbstractButton.class, ImageButton.class})
public abstract class ButtonToolTip1192Mixin {
    @Inject(method = "renderWidget", at = @At("TAIL"), require = 0)
    private void legacyconnector$legacyToolTip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        Gui1192Widgets.afterButtonDrawn((AbstractWidget) (Object) this, graphics, mouseX, mouseY);
    }
}
