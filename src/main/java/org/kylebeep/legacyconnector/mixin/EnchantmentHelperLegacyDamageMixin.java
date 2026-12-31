package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Enchantments1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.Enchantments1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The melee damage of 1.4.7 to 1.12.2 mod enchantments ({@code calcDamageByCreature}, {@code func_152376_a}, {@code calcModifierLiving}). 1.21.1 takes
 * an enchantment's damage from its data, which cannot call the mod, so a mod's sharpness added nothing to a hit (#717). Asked for a living attacker's
 * own hit only, as those versions did. The priority is below the coremod sites on the same method: their hooks get the total with this bonus.
 */
@Mixin(value = EnchantmentHelper.class, priority = 900)
public abstract class EnchantmentHelperLegacyDamageMixin {
    @ModifyReturnValue(method = "modifyDamage", at = @At("RETURN"), require = 0)
    private static float legacyconnector$enchantmentDamage(float total, ServerLevel level, ItemStack tool, Entity target, DamageSource source, float damage) {
        if (target == null || !(source.getDirectEntity() instanceof LivingEntity attacker) || source.getEntity() != attacker) return total;
        if (attacker instanceof net.minecraft.world.entity.Mob && LegacyMods.hasFamily("1.7.10")) total += org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.heldByMobBonus(tool);
        if (tool.getTagEnchantments().isEmpty()) return total;
        if (LegacyMods.hasFamily("1.12.2")) total += Enchantments1122.meleeBonus(tool, target);
        if (LegacyMods.hasFamily("1.7.10")) total += Enchantments1710.meleeBonus(tool, target);
        return total;
    }
}
