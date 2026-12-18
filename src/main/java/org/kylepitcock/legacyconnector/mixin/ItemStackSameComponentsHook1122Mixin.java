package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.world.item.ItemStack;
import org.kylepitcock.legacyconnector.mixinplugin.CoremodHook;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Coremod hook site (generic, {@code CoremodSitesGame1122b.TAG_MAPS_EQUAL}): 1.12.2 stacked items whose tags compared equal (NBTTagCompound.equals);
 * 1.21 compares their components here. Two stacks of one item that differ only in their profile component go to the hooks as 1.12 tags.
 */
@CoremodHook
@Mixin(ItemStack.class)
public abstract class ItemStackSameComponentsHook1122Mixin {
    @Inject(method = "isSameItemSameComponents", at = @At("RETURN"), cancellable = true, require = 0)
    private static void legacyconnector$coremodTagMapsEqual(ItemStack a, ItemStack b, CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ() && CoremodSitesGame1122b.TAG_MAPS_EQUAL.listed() && CoremodSitesGame1122b.sameButProfile(a, b)) cir.setReturnValue(true);
    }
}
