package org.kylebeep.legacyconnector.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesHeads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Coremod hook sites (generic, {@code CoremodSitesHeads.HEAL_AMOUNT}, {@code HEAL_REFUSED}, {@code HEAL_TOLD}): 1.7.10 and 1.12.2 coremods put a hook in front
 * of everything in {@code EntityLivingBase.heal} (before Forge's heal event), which could change the amount. A no-op without such hooks.
 */
@CoremodHook
@Mixin(LivingEntity.class)
public abstract class LivingEntityHealHookMixin {
    @ModifyVariable(method = "heal(F)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private float legacyconnector$coremodHeal(float amount) {
        return CoremodSitesHeads.healListed() ? CoremodSitesHeads.heal((LivingEntity) (Object) this, amount) : amount;
    }
}
