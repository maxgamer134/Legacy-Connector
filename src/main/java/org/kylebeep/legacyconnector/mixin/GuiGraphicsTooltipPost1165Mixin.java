package org.kylebeep.legacyconnector.mixin;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.client.Tooltips1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 36's tooltip post events ({@link Tooltips1165}): {@code PostBackground} where the pose moves to the tooltip's depth, right after the background
 * ({@code TooltipRenderUtil.renderTooltipBackground}) and before the text; {@code PostText} at the end. One flag test while no 1.16 mod listens.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsTooltipPost1165Mixin {
    @Shadow
    private ItemStack tooltipStack;

    @Inject(method = "renderTooltipInternal", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0,
            shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$tooltipBackground(Font font, List<ClientTooltipComponent> components, int x, int y, ClientTooltipPositioner positioner,
                                                   CallbackInfo ci) {
        Tooltips1165.afterBackground((GuiGraphicsExtractor) (Object) this, tooltipStack, font, components, x, y, positioner);
    }

    @Inject(method = "renderTooltipInternal", at = @At("TAIL"), require = 0)
    private void legacyconnector$tooltipPost(Font font, List<ClientTooltipComponent> components, int x, int y, ClientTooltipPositioner positioner,
                                             CallbackInfo ci) {
        Tooltips1165.afterTooltip((GuiGraphicsExtractor) (Object) this);
    }
}
