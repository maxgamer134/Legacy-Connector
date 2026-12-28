package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.illager.Pillager;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyCrossbowShots;
import org.spongepowered.asm.mixin.Mixin;

/**
 * 1.20.1's two {@code shootCrossbowProjectile} of the pillager and the piglin, put back for mods' hooks (E rows; the first calls the second, where hooks
 * redirect the aim); {@link LegacyCrossbowShots} calls the first for each shot. Applied before mods' mixins (priority).
 */
@Mixin(value = {Pillager.class, Piglin.class}, priority = 100)
public abstract class CrossbowMobShotLegacy1201Mixin {
    public void shootCrossbowProjectile(LivingEntity target, ItemStack crossbow, Projectile projectile, float angle) {
        this.shootCrossbowProjectile((LivingEntity) (Object) this, target, projectile, angle, 1.6F);
    }

    public void shootCrossbowProjectile(LivingEntity user, LivingEntity target, Projectile projectile, float angle, float velocity) {
        LegacyCrossbowShots.vanilla(user, target, projectile, angle, velocity);
    }
}
