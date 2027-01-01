package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.GameAsks1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Up to 1.7.10 Forge told of the entity a living one takes revenge on, too ({@code EntityLivingBase.setRevengeTarget}). */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHurtBy1710Mixin {
    @Inject(method = "setLastHurtByMob", at = @At("RETURN"))
    private void legacyconnector$revenge(LivingEntity attacker, CallbackInfo ci) {
        GameAsks1710.revenge((LivingEntity) (Object) this, attacker);
    }
}
