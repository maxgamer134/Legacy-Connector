package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantmentViews;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Predicate;

/** The enchanting table's candidates ask the legacy view of an enchantment a mixin changed (Forge 1.20.1 asked {@code canApplyAtEnchantingTable}). */
@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentViewsTable1201Mixin {
    @ModifyArg(method = "getAvailableEnchantmentResults", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;filter(Ljava/util/function/Predicate;)Ljava/util/stream/Stream;"), index = 0, require = 0)
    private static Predicate<Holder<Enchantment>> legacyconnector$viewPrimary(Predicate<Holder<Enchantment>> filter, @Local(argsOnly = true) ItemStack stack) {
        return holder -> LegacyEnchantmentViews.primary(stack, holder, filter.test(holder));
    }
}
