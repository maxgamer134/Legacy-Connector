package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.LegacyDurability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** As {@link RepairItemOldDamageMixin}: the grindstone combines two worn tools by the crafting grid's rule. */
@Mixin(GrindstoneMenu.class)
public abstract class GrindstoneOldDamageMixin {
    @Inject(method = "mergeItems", at = @At("RETURN"), require = 0)
    private void legacyconnector$oldDamage(ItemStack input, ItemStack additional, CallbackInfoReturnable<ItemStack> cir) {
        LegacyDurability.combined(input, additional, cir.getReturnValue());
    }
}
