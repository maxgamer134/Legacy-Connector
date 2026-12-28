package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArrowKnockback1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Up to 1.20.1 a mob's arrow was told the Punch level its shooter holds ({@code setEnchantmentEffectsFromEntity}, {@link ArrowKnockback1201}). */
@Mixin(ProjectileUtil.class)
public abstract class MobArrowKnockbackLegacy1201Mixin {
    @Inject(method = "getMobArrow", at = @At("RETURN"), require = 0)
    private static void legacyconnector$punch(LivingEntity shooter, ItemStack ammo, float velocity, ItemStack weapon, CallbackInfoReturnable<AbstractArrow> cir) {
        if (cir.getReturnValue() != null) ArrowKnockback1201.shot(cir.getReturnValue(), weapon);
    }
}
