package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.inventory.BigStacks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A broken inventory throws its stacks out in handfuls of 10 to 30: a chest of stacks of 8192 made eleven thousand entities ({@link BigStacks#piece}). */
@Mixin(Containers.class)
public abstract class ContainersBigStackMixin {
    @WrapOperation(method = "dropItemStack", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;split(I)Lnet/minecraft/world/item/ItemStack;"))
    private static ItemStack legacyconnector$largerHandfuls(ItemStack stack, int amount, Operation<ItemStack> original, Level level) {
        return original.call(stack, BigStacks.piece(stack, amount, level.random));
    }
}
