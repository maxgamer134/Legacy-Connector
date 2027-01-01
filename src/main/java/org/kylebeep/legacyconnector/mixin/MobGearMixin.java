package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.kylebeep.legacyconnector.core.MobGear;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A mob that finds an old mod's sword or armour, or has one, weighs it like the game's ({@link MobGear}). */
@Mixin(Mob.class)
public abstract class MobGearMixin {
    @Inject(method = "canReplaceCurrentItem", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$weighOldGear(ItemStack candidate, ItemStack existing, CallbackInfoReturnable<Boolean> cir) {
        if (existing.isEmpty()) return;
        MobGear.Answer answer = MobGear.compare(candidate.getItem(), existing.getItem());
        if (answer == null) return;
        if (answer != MobGear.Answer.LEAVE && MobGear.isArmor(candidate.getItem()) && EnchantmentHelper.has(existing, EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE)) answer = MobGear.Answer.LEAVE;
        cir.setReturnValue(answer == MobGear.Answer.EQUAL ? MobGear.replacesEqual(candidate, existing) : answer == MobGear.Answer.TAKE);
    }

    /** The old games compared two weapons by the items alone; 1.21.1 adds the mob's own attack damage to both and throws for a mob that has none. */
    @WrapOperation(method = "getApproximateAttackDamageWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Mob;getAttributeBaseValue(Lnet/minecraft/core/Holder;)D"))
    private double legacyconnector$withoutAttackDamage(Mob mob, Holder<Attribute> damage, Operation<Double> own) {
        return mob.getAttributes().hasAttribute(damage) ? own.call(mob, damage) : 0;
    }
}
