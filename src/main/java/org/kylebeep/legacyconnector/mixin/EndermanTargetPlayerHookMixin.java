package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.player.Player;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSites.CLOSEST_VULNERABLE}): the enderman's own search for the player who looks at it, which does not go through
 * the nearest-target goal's ({@link NearestTargetPlayerHookMixin}). A no-op without such a hook.
 */
@CoremodHook
@Mixin(targets = "net.minecraft.world.entity.monster.EnderMan$EndermanLookForPlayerGoal")
public abstract class EndermanTargetPlayerHookMixin {
    @Shadow
    @Final
    private EnderMan enderman;
    @Shadow
    @Final
    private TargetingConditions startAggroTargetConditions;

    @ModifyExpressionValue(method = "canUse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getNearestPlayer(Lnet/minecraft/world/entity/ai/targeting/TargetingConditions;Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraft/world/entity/player/Player;"),
            require = 0)
    private Player legacyconnector$coremodClosestVulnerable(Player found) {
        if (!CoremodSites.CLOSEST_VULNERABLE.listed()) return found;
        return CoremodSites.closestVulnerable(enderman, 64.0D, found, p -> startAggroTargetConditions.test(enderman, p));
    }
}
