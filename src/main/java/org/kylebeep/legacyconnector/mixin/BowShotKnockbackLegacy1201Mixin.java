package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArrowKnockback1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CrossbowShot1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What the weapon told its arrow up to 1.20.1: a bow its Punch level ({@code BowItem.releaseUsing}, {@link ArrowKnockback1201}), a crossbow that it was one
 * ({@code CrossbowItem.getArrow}, {@link CrossbowShot1201}).
 */
@Mixin(ProjectileWeaponItem.class)
public abstract class BowShotKnockbackLegacy1201Mixin {
    @Inject(method = "createProjectile", at = @At("RETURN"), require = 0)
    private void legacyconnector$punch(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean crit, CallbackInfoReturnable<Projectile> cir) {
        if (!(cir.getReturnValue() instanceof AbstractArrow arrow)) return;
        if ((Object) this instanceof BowItem) ArrowKnockback1201.shot(arrow, weapon);
        else if ((Object) this instanceof CrossbowItem) CrossbowShot1201.shotFrom(this, arrow);
    }
}
