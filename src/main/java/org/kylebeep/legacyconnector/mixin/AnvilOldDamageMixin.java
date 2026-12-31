package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.core.LegacyDurability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An old mod's worn tool on the anvil: quarters and sums are counted with the maximum the mod states (see {@link LegacyDurability}); the menu only reads it. */
@Mixin(AnvilMenu.class)
public abstract class AnvilOldDamageMixin {
    @WrapOperation(method = "createResult", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getMaxDamage()I"), require = 0)
    private int legacyconnector$statedMaximum(ItemStack stack, Operation<Integer> original) {
        return LegacyDurability.stated(stack, original.call(stack));
    }
}
