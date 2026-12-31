package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OldAnswers1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A legacy mod's slot is told in its own way that a player took everything ({@link OldAnswers1201#emptiedByPlayer}). */
@Mixin(Slot.class)
public abstract class SlotEmptied1201Mixin {
    @WrapOperation(method = "tryRemove", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/Slot;setByPlayer(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V"))
    private void legacyconnector$tellTheOldWay(Slot slot, ItemStack now, ItemStack before, Operation<Void> original) {
        if (!OldAnswers1201.emptiedByPlayer(slot, now)) original.call(slot, now, before);
    }
}
