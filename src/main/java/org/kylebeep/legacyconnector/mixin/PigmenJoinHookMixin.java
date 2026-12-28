package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesWorld.PIGMEN_JOIN}): 1.7.10 coremods decided whether the pigmen around join an attacked pigman.
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(ZombifiedPiglin.class)
public abstract class PigmenJoinHookMixin {
    @Inject(method = "alertOthers", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodPigmen(CallbackInfo ci) {
        if (CoremodSitesWorld.PIGMEN_JOIN.listed() && !CoremodSitesWorld.pigmenJoin((ZombifiedPiglin) (Object) this, ((LivingEntityHurtAccess) this).legacyconnector$lastHurt())) {
            ci.cancel();
        }
    }
}
