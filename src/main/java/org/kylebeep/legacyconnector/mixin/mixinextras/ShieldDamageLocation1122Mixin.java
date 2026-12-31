package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A shield turns away what comes from the front; where a 1.12.2 mod's damage comes from is what its own {@code getDamageLocation} says. */
@Mixin(LivingEntity.class)
public abstract class ShieldDamageLocation1122Mixin {
    @ModifyExpressionValue(method = "isDamageSourceBlocked", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/damagesource/DamageSource;getSourcePosition()Lnet/minecraft/world/phys/Vec3;"), require = 0)
    private Vec3 legacyconnector$ownLocation(Vec3 position, DamageSource source) {
        return legacyconnector.v1_12_2.net.minecraft.util.DamageSource.mcc$shieldLocation(source, position);
    }
}
