package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.Mob;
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
}
