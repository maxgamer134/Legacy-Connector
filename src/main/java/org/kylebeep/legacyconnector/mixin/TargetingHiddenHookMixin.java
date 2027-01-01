package org.kylebeep.legacyconnector.mixin;

import java.util.function.Predicate;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;

/**
 * Coremod hook site (generic, {@code CoremodSites1122.TARGET_HIDDEN}): 1.12.2 coremods put a hook first in {@code EntityAITarget.isSuitableTarget} that
 * decides whether the target suits the mob. Only the tasks that look for somebody to attack asked that method, after their own condition: a hook that finds a
 * target suitable answers for those only (an animal that follows food asks here too), and never for one the condition or the distance rules out (1.12.2 asked
 * both elsewhere). A no-op without such a hook.
 */
@CoremodHook
@Mixin(TargetingConditions.class)
public abstract class TargetingHiddenHookMixin {
    @Shadow
    private double range;
    @Shadow
    private boolean testInvisible;
    @Shadow
    @Final
    private boolean isCombat;
    @Shadow
    private Predicate<LivingEntity> selector;

    @Inject(method = "test", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodTargetHidden(LivingEntity attacker, LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (!CoremodSites1122.TARGET_HIDDEN.listed() || !(attacker instanceof Mob mob)) return;
        if (target.isSpectator() || selector != null && !selector.test(target)) {
            cir.setReturnValue(false);
            return;
        }
        Boolean suits = CoremodSites1122.targetSuits(mob, target);
        if (suits == null || suits && !isCombat) return;
        double reach = Math.max(range * (testInvisible ? target.getVisibilityPercent(mob) : 1.0), 2.0);
        cir.setReturnValue(suits && (range <= 0.0 || mob.distanceToSqr(target) <= reach * reach));
    }
}
