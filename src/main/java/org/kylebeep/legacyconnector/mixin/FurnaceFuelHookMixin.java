package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesHeads.FUEL} and {@code FUEL_1122}): 1.7.10 and 1.12.2 coremods put a hook at the head of {@code TileEntityFurnace.isItemFuel}, which
 * decides what a hopper may put into the fuel slot. A no-op without such a hook.
 */
@CoremodHook
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceFuelHookMixin {
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodFuelPlaced(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (slot != 1 || !CoremodSitesHeads.fuelListed()) return;
        Boolean answer = CoremodSitesHeads.isFuel(stack);
        // the game takes a bucket that is no fuel too
        if (answer != null && (answer || !stack.is(Items.BUCKET))) cir.setReturnValue(answer);
    }

    @Inject(method = "isFuel", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$coremodFuelAsked(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSitesHeads.fuelListed()) return;
        Boolean answer = CoremodSitesHeads.isFuel(stack);
        if (answer != null) cir.setReturnValue(answer);
    }
}
