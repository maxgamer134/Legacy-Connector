package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * A tooltip's text is drawn before its image components, as in 1.19.2 and older. There the tooltip ended its own text batch before the image
 * pass; 1.20 queues the text in the shared GUI buffer source ({@code Minecraft.renderBuffers().bufferSource()}) until the next flush. An older
 * image component that renders a model through that shared source and ends its batch under its own model-view transform (an item model scaled
 * and turned in the tooltip) drew the queued text with that transform, off its place. Flushing before each image restores the old order; the
 * text keeps its depth (z 400) and images still draw over the background as before.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsTooltipTextFirstMixin {
    @Shadow
    public abstract void flush();

    @Inject(method = "renderTooltipInternal", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipComponent;renderImage(Lnet/minecraft/client/gui/Font;IILnet/minecraft/client/gui/GuiGraphics;)V"), require = 0)
    private void legacyconnector$textBeforeImage(Font font, List<ClientTooltipComponent> components, int x, int y, ClientTooltipPositioner positioner,
                                                 CallbackInfo ci) {
        flush();
    }
}
