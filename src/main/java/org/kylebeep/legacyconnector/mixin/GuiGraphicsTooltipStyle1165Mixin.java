package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.kylebeep.legacyconnector.v1_16_5.client.TooltipStyle1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge 36's {@code RenderTooltipEvent.Pre.setMaxWidth} in the same frame ({@link TooltipStyle1165}): the result of each gathering is paired with the
 * elements it was wrapped from, and when a {@code Pre} listener set another width the tooltip is measured and drawn wrapped again with it. Each
 * handler is one flag test while no 1.16 mod touched a tooltip.
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsTooltipStyle1165Mixin {
    @ModifyExpressionValue(method = "*", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;gatherTooltipComponents(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;Ljava/util/Optional;IIILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
    private List<ClientTooltipComponent> legacyconnector$gatheredWithImage(List<ClientTooltipComponent> components) {
        return TooltipStyle1165.gathered(components);
    }

    @ModifyExpressionValue(method = "*", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;gatherTooltipComponents(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;IIILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
    private List<ClientTooltipComponent> legacyconnector$gathered(List<ClientTooltipComponent> components) {
        return TooltipStyle1165.gathered(components);
    }

    @ModifyExpressionValue(method = "*", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;gatherTooltipComponentsFromElements(Lnet/minecraft/world/item/ItemStack;Ljava/util/List;IIILnet/minecraft/client/gui/Font;)Ljava/util/List;"))
    private List<ClientTooltipComponent> legacyconnector$gatheredFromElements(List<ClientTooltipComponent> components) {
        return TooltipStyle1165.gathered(components);
    }

    @WrapOperation(method = "renderTooltipInternal", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;onRenderTooltipPre(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIILjava/util/List;Lnet/minecraft/client/gui/Font;Lnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;)Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Pre;"))
    private RenderTooltipEvent.Pre legacyconnector$pre(ItemStack stack, GuiGraphicsExtractor graphics, int x, int y, int screenWidth, int screenHeight,
            List<ClientTooltipComponent> components, Font font, ClientTooltipPositioner positioner, Operation<RenderTooltipEvent.Pre> original) {
        RenderTooltipEvent.Pre pre = original.call(stack, graphics, x, y, screenWidth, screenHeight, components, font, positioner);
        TooltipStyle1165.afterPre(pre, components, x);
        return pre;
    }

    @ModifyVariable(method = "renderTooltipInternal", argsOnly = true, ordinal = 0, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/event/RenderTooltipEvent$Pre;isCanceled()Z"))
    private List<ClientTooltipComponent> legacyconnector$rewrapped(List<ClientTooltipComponent> components) {
        return TooltipStyle1165.components(components);
    }

    @Inject(method = "renderTooltipInternal", require = 0, at = @At("RETURN"))
    private void legacyconnector$done(Font font, List<ClientTooltipComponent> components, int x, int y, ClientTooltipPositioner positioner, CallbackInfo ci) {
        TooltipStyle1165.done();
    }
}
