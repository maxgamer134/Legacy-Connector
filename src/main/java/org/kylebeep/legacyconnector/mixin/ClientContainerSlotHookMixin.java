package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites of container screens (generic, {@link CoremodSitesClient#SLOT_DRAW_START}, {@link CoremodSitesClient#SLOT_DRAW_END},
 * {@link CoremodSitesClient#SLOT_STACK_ITEM}, {@link CoremodSitesClient#SLOT_STACK_OVERLAY}, {@link CoremodSitesClient#HOTBAR_KEY}): 1.7.10's
 * {@code GuiContainer} slot drawing and number-key swap. Only screens hosting a legacy GUI offer values (the others have no legacy view), except for a click
 * ({@link CoremodSitesClient#WINDOW_CLICK}), which every container screen offers; no-ops without such hooks.
 */
@CoremodHook
@Mixin(AbstractContainerScreen.class)
public abstract class ClientContainerSlotHookMixin {
    private static final String CONTENTS = "renderSlotContents(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/inventory/Slot;Ljava/lang/String;)V";

    @Shadow
    protected Slot hoveredSlot;

    private AbstractContainerScreen<?> legacyconnector$screen() {
        return (AbstractContainerScreen<?>) (Object) this;
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodWindowClick(double x, double y, int button, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {
        if (CoremodSitesClient.WINDOW_CLICK.listed() && CoremodSitesClient.windowClicked(legacyconnector$screen(), x, y, button)) cir.setReturnValue(true);
    }

    @Inject(method = "renderSlot(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodSlotDrawStart(GuiGraphics graphics, Slot slot, CallbackInfo ci) {
        if (CoremodSitesClient.SLOT_DRAW_START.listed()) CoremodSitesClient.slotDrawn(CoremodSitesClient.SLOT_DRAW_START, legacyconnector$screen(), graphics, slot);
    }

    @Inject(method = "renderSlot(Lnet/minecraft/client/gui/GuiGraphics;Lnet/minecraft/world/inventory/Slot;)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodSlotDrawEnd(GuiGraphics graphics, Slot slot, CallbackInfo ci) {
        if (CoremodSitesClient.SLOT_DRAW_END.listed()) CoremodSitesClient.slotDrawn(CoremodSitesClient.SLOT_DRAW_END, legacyconnector$screen(), graphics, slot);
    }

    @WrapOperation(method = CONTENTS, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;renderItem(Lnet/minecraft/world/item/ItemStack;III)V"),
            require = 0)
    private void legacyconnector$coremodSlotStackItem(GuiGraphics graphics, ItemStack stack, int x, int y, int seed, Operation<Void> original,
            @Local(argsOnly = true) Slot slot) {
        if (CoremodSitesClient.SLOT_STACK_ITEM.listed()) stack = CoremodSitesClient.slotStack(CoremodSitesClient.SLOT_STACK_ITEM, legacyconnector$screen(), stack, slot);
        if (!stack.isEmpty()) original.call(graphics, stack, x, y, seed);
    }

    @WrapOperation(method = CONTENTS, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;renderFakeItem(Lnet/minecraft/world/item/ItemStack;III)V"),
            require = 0)
    private void legacyconnector$coremodSlotStackFakeItem(GuiGraphics graphics, ItemStack stack, int x, int y, int seed, Operation<Void> original,
            @Local(argsOnly = true) Slot slot) {
        if (CoremodSitesClient.SLOT_STACK_ITEM.listed()) stack = CoremodSitesClient.slotStack(CoremodSitesClient.SLOT_STACK_ITEM, legacyconnector$screen(), stack, slot);
        if (!stack.isEmpty()) original.call(graphics, stack, x, y, seed);
    }

    @WrapOperation(method = CONTENTS, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphics;renderItemDecorations(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;IILjava/lang/String;)V"),
            require = 0)
    private void legacyconnector$coremodSlotStackOverlay(GuiGraphics graphics, Font font, ItemStack stack, int x, int y, String text, Operation<Void> original,
            @Local(argsOnly = true) Slot slot) {
        if (CoremodSitesClient.SLOT_STACK_OVERLAY.listed()) stack = CoremodSitesClient.slotStack(CoremodSitesClient.SLOT_STACK_OVERLAY, legacyconnector$screen(), stack, slot);
        if (!stack.isEmpty()) original.call(graphics, font, stack, x, y, text);
    }

    @WrapOperation(method = "checkHotbarKeyPressed(II)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/KeyMapping;isActiveAndMatches(Lcom/mojang/blaze3d/platform/InputConstants$Key;)Z"), require = 0)
    private boolean legacyconnector$coremodHotbarKey(KeyMapping key, InputConstants.Key input, Operation<Boolean> original) {
        boolean matches = original.call(key, input);
        if (!matches || !CoremodSitesClient.HOTBAR_KEY.listed()) return matches;
        return CoremodSitesClient.hotbarKey(legacyconnector$screen(), hoveredSlot, key);
    }
}
