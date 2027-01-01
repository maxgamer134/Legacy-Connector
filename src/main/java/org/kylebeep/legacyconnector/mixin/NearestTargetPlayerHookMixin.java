package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.TargetGoal;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;

/**
 * Coremod hook site (generic, {@code CoremodSites.CLOSEST_VULNERABLE}): 1.7.10 coremods replaced the world's "closest player a mob may attack" lookup.
 * Where the goal of a mob that used that lookup searches for players, the hook can name another one or none; the goal's own conditions (in sight, angry
 * at them) still hold for that player. A no-op without such a hook.
 */
@CoremodHook
@Mixin(NearestAttackableTargetGoal.class)
public abstract class NearestTargetPlayerHookMixin extends TargetGoal {
    @Shadow
    protected Class<?> targetType;
    @Shadow
    protected LivingEntity target;
    @Shadow
    protected TargetingConditions targetConditions;

    protected NearestTargetPlayerHookMixin(Mob mob, boolean mustSee) {
        super(mob, mustSee);
    }

    @Inject(method = "findTarget", at = @At("TAIL"), require = 0)
    private void legacyconnector$coremodClosestVulnerable(CallbackInfo ci) {
        if (targetType != Player.class || !CoremodSites.CLOSEST_VULNERABLE.listed()) return;
        this.target = CoremodSites.closestVulnerable(this.mob, this.getFollowDistance(), (Player) this.target, p -> this.targetConditions.test(this.mob, p));
    }
}
