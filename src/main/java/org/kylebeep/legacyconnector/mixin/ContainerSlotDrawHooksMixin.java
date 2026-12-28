package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.compat.nei.ContainerHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NEI's draw handlers put pictures under and over the item of every slot; NeoForge posts no event round a slot. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerSlotDrawHooksMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderSlot(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/inventory/Slot;)V"),
            require = 0)
    private void legacyconnector$slotDrawHandlers(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics, Slot slot, Operation<Void> original) {
        ContainerHooks.slot(screen, graphics, slot, () -> original.call(screen, graphics, slot));
    }
}
