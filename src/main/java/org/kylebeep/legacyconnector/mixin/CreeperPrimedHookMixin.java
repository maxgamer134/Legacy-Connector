package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.monster.Creeper;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesMobs;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesMobs.CREEPER_PRIMED}): a 1.7.10 mixin or coremod that stands in for the sound a creeper makes when its fuse
 * is lit. A no-op without such a hook.
 */
@CoremodHook
@Mixin(Creeper.class)
public abstract class CreeperPrimedHookMixin {
    @WrapWithCondition(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/Creeper;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"),
            require = 0)
    private boolean legacyconnector$coremodCreeperPrimed(Creeper creeper, SoundEvent sound, float volume, float pitch) {
        return !CoremodSitesMobs.CREEPER_PRIMED.listed() || !CoremodSitesMobs.creeperPrimed(EntityBridge.wrap(creeper), volume, pitch);
    }
}
