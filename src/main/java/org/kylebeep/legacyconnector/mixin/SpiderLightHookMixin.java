package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesWorld.SPIDER_LIGHT}): 1.7.10 coremods changed the brightness above which a spider leaves
 * players alone (0.5). A no-op without such hooks.
 */
@CoremodHook
@Mixin(targets = "net.minecraft.world.entity.monster.spider.Spider$SpiderTargetGoal")
public abstract class SpiderLightHookMixin extends NearestAttackableTargetGoal<net.minecraft.world.entity.LivingEntity> {
    private SpiderLightHookMixin(Mob mob) {
        super(mob, net.minecraft.world.entity.LivingEntity.class, true);
    }

    @ModifyExpressionValue(method = "canUse", at = @At(value = "CONSTANT", args = "floatValue=0.5"), require = 0)
    private float legacyconnector$coremodSpiderLight(float threshold) {
        return CoremodSitesWorld.SPIDER_LIGHT.listed() ? CoremodSitesWorld.spiderThreshold(this.mob, threshold) : threshold;
    }
}
