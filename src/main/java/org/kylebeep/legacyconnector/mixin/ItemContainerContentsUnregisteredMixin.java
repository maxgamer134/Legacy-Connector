package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.kylebeep.legacyconnector.core.UnregisteredItems;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The contents a carried shulker box is saved with: such a stack is an empty slot there ({@link UnregisteredItems}), or the box itself could not be saved. */
@Mixin(ItemContainerContents.class)
public abstract class ItemContainerContentsUnregisteredMixin {
    @WrapOperation(method = "asSlots", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z"), require = 0)
    private boolean legacyconnector$emptySlot(ItemStack stack, Operation<Boolean> original) {
        return original.call(stack) || UnregisteredItems.lost(stack);
    }
}
