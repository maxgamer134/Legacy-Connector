package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.core.Holder;
import net.minecraft.world.item.enchantment.Enchantment;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantmentViews;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The 1.21.1 enchantment answers a legacy mixin may have changed ({@link LegacyEnchantmentViews}): compatibility and the level and cost range ask the
 * entry's legacy view when a mixin changed its stand-in class. Otherwise the answer is 1.21.1's.
 */
@Mixin(Enchantment.class)
public abstract class EnchantmentViews1201Mixin {
    @ModifyReturnValue(method = "areCompatible", at = @At("RETURN"), require = 0)
    private static boolean legacyconnector$viewCompatible(boolean original, Holder<Enchantment> first, Holder<Enchantment> second) {
        return LegacyEnchantmentViews.compatible(first, second, original);
    }

    @ModifyReturnValue(method = "getMaxLevel", at = @At("RETURN"), require = 0)
    private int legacyconnector$viewMaxLevel(int original) {
        return LegacyEnchantmentViews.number((Enchantment) (Object) this, 0, 0, original);
    }

    @ModifyReturnValue(method = "getMinCost", at = @At("RETURN"), require = 0)
    private int legacyconnector$viewMinCost(int original, int level) {
        return LegacyEnchantmentViews.number((Enchantment) (Object) this, 1, level, original);
    }

    @ModifyReturnValue(method = "getMaxCost", at = @At("RETURN"), require = 0)
    private int legacyconnector$viewMaxCost(int original, int level) {
        return LegacyEnchantmentViews.number((Enchantment) (Object) this, 2, level, original);
    }
}
