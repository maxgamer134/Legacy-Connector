package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import org.kylebeep.legacyconnector.v1_20_1.ParticleBatches;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Particles of 1.13.2 to 1.20.1 mods draw with the tesselator's builder, as in their game: see {@link ParticleBatches}. Every other particle draws as it does. */
@Mixin(ParticleEngine.class)
public abstract class ParticleEngineBatchLegacyMixin {
    @WrapOperation(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;render(Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/minecraft/client/Camera;F)V"),
            require = 0)
    private void legacyconnector$intoItsBatch(Particle particle, VertexConsumer consumer, Camera camera, float partialTick, Operation<Void> original) {
        ParticleBatches.render(particle, consumer, to -> original.call(particle, to, camera, partialTick));
    }

    @WrapOperation(method = "render(Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;Ljava/util/function/Predicate;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;build()Lcom/mojang/blaze3d/vertex/MeshData;"), require = 0)
    private MeshData legacyconnector$buildTheLast(BufferBuilder batch, Operation<MeshData> original) {
        return ParticleBatches.build(batch, original::call);
    }
}
