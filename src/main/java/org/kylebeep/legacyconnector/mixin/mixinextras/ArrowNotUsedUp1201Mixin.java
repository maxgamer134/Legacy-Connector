package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArrowPickup1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A translated mod's arrow from an Infinity bow or a creative player's: only for creative players to pick up ({@link ArrowPickup1201#shot}). */
@Mixin(ProjectileWeaponItem.class)
public abstract class ArrowNotUsedUp1201Mixin {
    @WrapOperation(method = "shoot", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ProjectileWeaponItem;createProjectile(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;Z)Lnet/minecraft/world/entity/projectile/Projectile;"),
            require = 0)
    private Projectile legacyconnector$notUsedUp(ProjectileWeaponItem self, Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammo, boolean critical,
            Operation<Projectile> original) {
        return ArrowPickup1201.shot(weapon, ammo, stack -> original.call(self, level, shooter, weapon, stack, critical));
    }
}
