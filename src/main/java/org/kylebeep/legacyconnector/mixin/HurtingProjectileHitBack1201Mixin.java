package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.projectile.hurtingprojectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import org.kylebeep.legacyconnector.v1_20_1.migrate.HitRules1201;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A legacy mod's fireball flies back when it is hit, as up to 1.20.1; 1.21.1 turns only the types of {@code redirectable_projectile}, before the hit. */
@Mixin({AbstractHurtingProjectile.class, Fireball.class})
public abstract class HurtingProjectileHitBack1201Mixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void legacyconnector$hitBack(DamageSource source, float amount, CallbackInfoReturnable<Boolean> cir) {
        Boolean turned = HitRules1201.hitBack((AbstractHurtingProjectile) (Object) this, source);
        if (turned != null) cir.setReturnValue(turned);
    }
}
