package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import org.kylebeep.legacyconnector.client.FaintParticles;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Particles of 1.13.2 to 1.16.5 mods on the game's sheets are kept and drawn with their version's alpha limit ({@link FaintParticles}): the engine asks a
 * particle for its type once, when it takes it in. Every other particle keeps its type.
 */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineFaintMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;getRenderType()Lnet/minecraft/client/particle/ParticleRenderType;"),
            require = 0)
    private ParticleRenderType legacyconnector$limitOfItsVersion(Particle particle, Operation<ParticleRenderType> original) {
        return FaintParticles.typeOf(particle, original.call(particle));
    }

    @Inject(method = "render(Llegacyconnector/v1_21_1/net/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/ParticleRenderType;begin(Lcom/mojang/blaze3d/vertex/Tesselator;Lnet/minecraft/client/renderer/texture/TextureManager;)Lcom/mojang/blaze3d/vertex/BufferBuilder;"),
            require = 0)
    private void legacyconnector$beforeTheNext(CallbackInfo ci) {
        FaintParticles.next();
    }

    @Inject(method = "render(Llegacyconnector/v1_21_1/net/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;depthMask(Z)V"), require = 0)
    private void legacyconnector$beforeTheReset(CallbackInfo ci) {
        FaintParticles.ended();
    }
}
