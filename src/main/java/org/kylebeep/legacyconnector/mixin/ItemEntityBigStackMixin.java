package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Two stacks on the ground that are one stack together become one of at most 64: with an item that stacks to thousands the larger one was cut down to 64 and the
 * rest handed to the other, back and forth. Up to 1.12.2 they joined whole, as they do here where a stack holds more than 99.
 */
@Mixin(ItemEntity.class)
public abstract class ItemEntityBigStackMixin {
    @ModifyExpressionValue(method = "merge(Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "CONSTANT", args = "intValue=64"))
    private static int legacyconnector$wholeStack(int most, ItemEntity entity, ItemStack destination, ItemStack origin) {
        int full = destination.getMaxStackSize();
        return full > Item.ABSOLUTE_MAX_STACK_SIZE ? full : most;
    }
}
