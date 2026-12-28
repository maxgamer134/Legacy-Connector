package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyTooltipUpdater;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1's {@code AbstractWidget.render} called {@code updateTooltip()} after {@code renderWidget} while the widget was visible; a translated widget that
 * overrides it implements {@link LegacyTooltipUpdater} (loader {@code mark:} row) and gets that call here, at the end of the 1.21.1 render (which shows the
 * widget's own tooltip first, as 1.20.1's {@code AbstractWidget.updateTooltip} did). Other widgets are untouched.
 */
@Mixin(AbstractWidget.class)
public abstract class AbstractWidgetLegacyTooltipMixin {
    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void legacyconnector$legacyUpdateTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (this instanceof LegacyTooltipUpdater updater && ((AbstractWidget) (Object) this).visible) updater.updateTooltip();
    }
}
