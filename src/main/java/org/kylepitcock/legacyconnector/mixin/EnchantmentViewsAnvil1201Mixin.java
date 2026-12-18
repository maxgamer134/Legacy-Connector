package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantmentViews;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The anvil's item test asks the legacy view of the enchantment when a mixin changed it (1.20.1 asked {@code canEnchant}); {@link LegacyEnchantmentViews}. */
@Mixin(AnvilMenu.class)
public abstract class EnchantmentViewsAnvil1201Mixin {
    @WrapOperation(method = "createResult", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;supportsEnchantment(Lnet/minecraft/core/Holder;)Z"), require = 0)
    private boolean legacyconnector$viewSupports(ItemStack stack, Holder<Enchantment> holder, Operation<Boolean> original) {
        return LegacyEnchantmentViews.supports(stack, holder, original.call(stack, holder));
    }
}
