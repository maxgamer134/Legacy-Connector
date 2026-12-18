package org.kylepitcock.legacyconnector.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentTarget;
import org.apache.commons.lang3.mutable.MutableFloat;
import org.kylepitcock.legacyconnector.v1_20_1.migrate.LegacyEnchantmentViews;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Damage bonus, damage protection and the post-attack hooks ask the legacy view of an enchantment a 1.19.2/1.20.1 mixin changed (1.20.1 asked
 * {@code getDamageBonus}, {@code getDamageProtection}, {@code doPostAttack}, {@code doPostHurt}). Entries without such a mixin are not touched.
 */
@Mixin(Enchantment.class)
public abstract class EnchantmentViewsCombat1201Mixin {
    @Unique
    private static final ThreadLocal<float[]> legacyconnector$before = ThreadLocal.withInitial(() -> new float[1]);

    @Inject(method = "modifyDamage", at = @At("HEAD"), require = 0)
    private void legacyconnector$damageHead(ServerLevel level, int enchantmentLevel, ItemStack tool, Entity entity, DamageSource source, MutableFloat damage, CallbackInfo ci) {
        legacyconnector$before.get()[0] = damage.floatValue();
    }

    @Inject(method = "modifyDamage", at = @At("TAIL"), require = 0)
    private void legacyconnector$damage(ServerLevel level, int enchantmentLevel, ItemStack tool, Entity entity, DamageSource source, MutableFloat damage, CallbackInfo ci) {
        LegacyEnchantmentViews.damage((Enchantment) (Object) this, enchantmentLevel, tool, entity, damage, legacyconnector$before.get()[0]);
    }

    @Inject(method = "modifyDamageProtection", at = @At("HEAD"), require = 0)
    private void legacyconnector$protectionHead(ServerLevel level, int enchantmentLevel, ItemStack stack, Entity entity, DamageSource source, MutableFloat protection, CallbackInfo ci) {
        legacyconnector$before.get()[0] = protection.floatValue();
    }

    @Inject(method = "modifyDamageProtection", at = @At("TAIL"), require = 0)
    private void legacyconnector$protection(ServerLevel level, int enchantmentLevel, ItemStack stack, Entity entity, DamageSource source, MutableFloat protection, CallbackInfo ci) {
        LegacyEnchantmentViews.protection((Enchantment) (Object) this, enchantmentLevel, source, protection, legacyconnector$before.get()[0]);
    }

    @Inject(method = "doPostAttack(Lnet/minecraft/server/level/ServerLevel;ILnet/minecraft/world/item/enchantment/EnchantedItemInUse;Lnet/minecraft/world/item/enchantment/EnchantmentTarget;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;)V",
            at = @At("TAIL"), require = 0)
    private void legacyconnector$postAttack(ServerLevel level, int enchantmentLevel, EnchantedItemInUse item, EnchantmentTarget target, Entity entity, DamageSource source, CallbackInfo ci) {
        if (target == EnchantmentTarget.ATTACKER || target == EnchantmentTarget.VICTIM) {
            LegacyEnchantmentViews.postAttack((Enchantment) (Object) this, enchantmentLevel, item.owner(), target == EnchantmentTarget.VICTIM, entity, source);
        }
    }
}
