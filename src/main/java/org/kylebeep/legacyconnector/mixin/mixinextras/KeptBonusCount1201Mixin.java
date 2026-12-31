package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import org.kylebeep.legacyconnector.v1_20_1.migrate.KeptLootEnchantment1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A fortune bonus kept by a mod since before this world asks for this world's enchantment ({@link KeptLootEnchantment1201}). */
@Mixin(ApplyBonusCount.class)
public abstract class KeptBonusCount1201Mixin {
    @ModifyExpressionValue(method = "run(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/storage/loot/LootContext;)Lnet/minecraft/world/item/ItemStack;", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/level/storage/loot/functions/ApplyBonusCount;enchantment:Lnet/minecraft/core/Holder;"), require = 0)
    private Holder<Enchantment> legacyconnector$thisWorldsEnchantment(Holder<Enchantment> kept, ItemStack stack, LootContext context) {
        return KeptLootEnchantment1201.in(context.getLevel().registryAccess(), kept);
    }
}
