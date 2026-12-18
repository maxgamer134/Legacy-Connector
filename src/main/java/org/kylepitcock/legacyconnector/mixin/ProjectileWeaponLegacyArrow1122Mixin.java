package org.kylepitcock.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A mod's 1.12 arrow fired from a vanilla bow or crossbow: the arrow is the one the mod's {@code ItemArrow.createArrow} makes (the
 * modern weapon asks only an {@code ArrowItem}, and a hosted 1.12 arrow is not one), and the mod's {@code isInfinite} decides whether it
 * is used up. No change for any other ammo.
 */
@Mixin(ProjectileWeaponItem.class)
public abstract class ProjectileWeaponLegacyArrow1122Mixin {
    @Inject(method = "createProjectile", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$legacyArrow(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean critical,
            CallbackInfoReturnable<Projectile> cir) {
        Projectile arrow = org.kylepitcock.legacyconnector.v1_12_2.bridge.Arrows1122.create(level, shooter, weapon, ammo, critical);
        if (arrow != null) cir.setReturnValue(arrow);
    }

    @ModifyExpressionValue(method = "useAmmo", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hasInfiniteMaterials()Z"))
    private static boolean legacyconnector$legacyInfinite(boolean original, ItemStack weapon, ItemStack ammo, LivingEntity shooter, boolean intangible) {
        return original || org.kylepitcock.legacyconnector.v1_12_2.bridge.Arrows1122.infinite(ammo, weapon, shooter);
    }
}
