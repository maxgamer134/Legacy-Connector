package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.particle.ParticleEngine;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round10ClientCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.20.1's particle engine called each render type's {@code end(Tesselator)} after drawing its particles; 1.21.1 draws the type's builder itself and
 * has no end. A translated 1.20.1 type's own end (resetting the state its begin set) runs after the draw: before the next type begins and before the
 * engine's final state reset ({@link Round10ClientCompat#flushParticleEnd}). Nothing is pending for 1.21.1 types.
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineLegacyEnd1201Mixin {
    @Inject(method = "render(Llegacyconnector/v1_21_1/net/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleRenderType;begin(Lcom/mojang/blaze3d/vertex/Tesselator;Lnet/minecraft/client/renderer/texture/TextureManager;)Lcom/mojang/blaze3d/vertex/BufferBuilder;"),
            require = 0)
    private void legacyconnector$endBeforeNextBegin(CallbackInfo ci) {
        Round10ClientCompat.flushParticleEnd();
    }

    @Inject(method = "render(Llegacyconnector/v1_21_1/net/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V"), require = 0)
    private void legacyconnector$endBeforeReset(CallbackInfo ci) {
        Round10ClientCompat.flushParticleEnd();
    }
}
