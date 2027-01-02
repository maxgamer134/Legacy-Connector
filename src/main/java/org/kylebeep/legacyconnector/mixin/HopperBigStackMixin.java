package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.kylebeep.legacyconnector.core.inventory.BigStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * A hopper puts a dropped stack it takes up whole into an empty slot, and the slot cuts it to its limit: what was more is gone. Stacks larger than a slot exist
 * where an old mod's or script's item stacks to more than 99; what does not fit stays in the stack, for the next slot or on the ground.
 */
@Mixin(HopperBlockEntity.class)
public abstract class HopperBigStackMixin {
    @WrapOperation(method = "tryMoveInItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/Container;setItem(ILnet/minecraft/world/item/ItemStack;)V"))
    private static void legacyconnector$putWhatFits(Container into, int slot, ItemStack stack, Operation<Void> original, @Share("rest") LocalRef<ItemStack> rest) {
        if (stack.getCount() <= 1 || stack.getCount() <= into.getMaxStackSize(stack)) {
            original.call(into, slot, stack);
            return;
        }
        rest.set(stack);
        BigStacks.put(into, slot, stack);
    }

    @ModifyReturnValue(method = "tryMoveInItem", at = @At("RETURN"))
    private static ItemStack legacyconnector$whatIsLeft(ItemStack left, @Share("rest") LocalRef<ItemStack> rest) {
        ItemStack kept = rest.get();
        return kept != null ? kept : left;
    }
}
