package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** {@link FurnaceFuelHookMixin} for the furnace screen: {@code ContainerFurnace.transferStackInSlot} asked {@code isItemFuel} as well. */
@CoremodHook
@Mixin(AbstractFurnaceMenu.class)
public abstract class FurnaceMenuFuelHookMixin {
    @Inject(method = "isFuel", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodFuelMoved(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesHeads.fuelListed()) return;
        Boolean answer = CoremodSitesHeads.isFuel(stack);
        if (answer != null) cir.setReturnValue(answer);
    }
}
