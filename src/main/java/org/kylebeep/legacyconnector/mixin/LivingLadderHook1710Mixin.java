package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesEnds1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook site {@code CoremodSitesEnds1710.ON_LADDER}: the answer of {@code EntityLivingBase.isOnLadder}. A no-op without such a hook. */
@CoremodHook
@Mixin(LivingEntity.class)
public abstract class LivingLadderHook1710Mixin {
    @ModifyReturnValue(method = "onClimbable", at = @At("RETURN"), require = 0)
    private boolean legacyconnector$coremodOnLadder(boolean on) {
        return CoremodSitesEnds1710.ON_LADDER.listed() ? CoremodSitesEnds1710.onLadder((LivingEntity) (Object) this, on) : on;
    }
}
