package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesGame1122b.SHIELD_BLOCKED}, {@code TRAVEL}): 1.12.2 coremods act when a shield blocks an attack (before
 * the attacker's knockback), and answer the travel input of a living entity (a cancelled answer skips the movement). A no-op without such a hook.
 */
@CoremodHook
@Mixin(LivingEntity.class)
public abstract class LivingEntityHookGame1122bMixin {
    @Inject(method = "blockUsingShield", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodG2bShieldBlocked(LivingEntity attacker, CallbackInfo ci) {
        if (CoremodSitesGame1122b.SHIELD_BLOCKED.listed()) CoremodSitesGame1122b.shieldBlocked(this, attacker);
    }

    @WrapMethod(method = "travel", require = 0)
    private void legacyconnector$coremodG2bTravel(Vec3 input, Operation<Void> original) {
        if (!CoremodSitesGame1122b.TRAVEL.listed()) {
            original.call(input);
            return;
        }
        Vec3 moved = CoremodSitesGame1122b.travel((LivingEntity) (Object) this, input);
        if (moved != null) original.call(moved);
        else if (((LivingEntity) (Object) this).level().isClientSide) org.kylebeep.legacyconnector.core.client.OldView.moved((LivingEntity) (Object) this);
    }

    @Inject(method = "tickHeadTurn", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodBodyTurn(float yRot, float animStep, org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Float> cir) {
        if (org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.BODY_TURN.listed()) {
            Float step = org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSitesGame1122.bodyTurned((LivingEntity) (Object) this, yRot, animStep);
            if (step != null) cir.setReturnValue(step);
        }
    }
}
