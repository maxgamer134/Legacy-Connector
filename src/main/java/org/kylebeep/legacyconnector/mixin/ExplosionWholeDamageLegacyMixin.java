package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.core.OldExplosions;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** An explosion made by an old mod hurts by whole numbers, rounded down, as up to 1.20.1, and one of a mod before 1.9 with that game's factor ({@link OldExplosions}). */
@Mixin(Explosion.class)
public abstract class ExplosionWholeDamageLegacyMixin {
    @Unique private boolean legacyconnector$whole;
    @Unique private boolean legacyconnector$eightfold;

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Explosion$BlockInteraction;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/particles/ParticleOptions;Lnet/minecraft/core/Holder;)V",
            at = @At("RETURN"), require = 0)
    private void legacyconnector$whoMadeIt(Level level, Entity source, DamageSource damage, ExplosionDamageCalculator calculator, double x, double y, double z,
            float radius, boolean fire, Explosion.BlockInteraction blocks, ParticleOptions small, ParticleOptions large, Holder<?> sound, CallbackInfo ci) {
        Class<?> maker = level == null || level.isClientSide ? null : OldExplosions.maker(source);
        legacyconnector$whole = maker != null;
        legacyconnector$eightfold = maker != null && OldExplosions.beforeCombatUpdate(LegacyCallers.writtenFor(maker));
    }

    @ModifyExpressionValue(method = "explode", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;getEntityDamageAmount(Lnet/minecraft/world/level/Explosion;Lnet/minecraft/world/entity/Entity;)F"))
    private float legacyconnector$wholeDamage(float damage) {
        if (legacyconnector$eightfold) damage = OldExplosions.beforeSeven(damage);
        return legacyconnector$whole ? OldExplosions.whole(damage) : damage;
    }
}
