package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.client.GameParticles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesHeads.Client.PARTICLE} and {@code PARTICLE_1122}): the particles of the game itself passed the old
 * {@code addEffect} too. Applied only when a coremod hooks that method ({@code LegacyMixinPlugin.ONLY_WITH_HOOK}).
 */
@CoremodHook
@Mixin(ParticleEngine.class)
public abstract class ParticleAddedHookMixin {
    @Inject(method = "add", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodAdded(Particle particle, CallbackInfo ci) {
        if (GameParticles.refused(particle)) ci.cancel();
    }
}
