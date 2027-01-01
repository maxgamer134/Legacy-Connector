package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.LiveEnchantments;
import org.spongepowered.asm.mixin.Mixin;

/** The enchanting table asks old mods' enchantments for their levels, costs and items at each use ({@link LiveEnchantments}). Priority as {@link EnchantCandidates1201Mixin}. */
@Mixin(value = EnchantmentHelper.class, priority = 10000)
public abstract class EnchantLiveLevelsMixin {
    @WrapMethod(method = "getAvailableEnchantmentResults", require = 0)
    private static List<EnchantmentInstance> legacyconnector$liveLevels(int level, ItemStack stack, Stream<Holder<Enchantment>> possible,
            Operation<List<EnchantmentInstance>> original) {
        if (!LegacyMods.hasFamily("1.12.2") && !LegacyMods.hasFamily("1.7.10")) return original.call(level, stack, possible);
        var offered = possible.toList();
        return LiveEnchantments.asked(original.call(level, stack, offered.stream()), level, stack, offered);
    }
}
