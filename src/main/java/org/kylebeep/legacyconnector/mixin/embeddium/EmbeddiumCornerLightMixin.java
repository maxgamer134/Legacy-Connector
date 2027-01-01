package org.kylebeep.legacyconnector.mixin.embeddium;

import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.kylebeep.legacyconnector.compat.sodium.EmbeddiumCornerLight;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumCornerLightMixin} at Embeddium's place for it, see {@link EmbeddiumCornerLight}. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class EmbeddiumCornerLightMixin {
    @Inject(method = "renderModel(Lorg/embeddedt/embeddium/api/render/chunk/BlockRenderContext;Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildBuffers;)V",
            at = @At("HEAD"), remap = false, require = 0)
    private void legacyconnector$nextBlock(@Coerce Object context, @Coerce Object buffers, CallbackInfo ci) {
        if (context instanceof DrawnBlock block) EmbeddiumCornerLight.nextBlock(block.state());
    }

    @Inject(method = "getVertexLight(Lorg/embeddedt/embeddium/api/render/chunk/BlockRenderContext;Lorg/embeddedt/embeddium/impl/model/light/LightPipeline;"
            + "Lnet/minecraft/core/Direction;Lorg/embeddedt/embeddium/impl/model/quad/BakedQuadView;)Lorg/embeddedt/embeddium/impl/model/light/data/QuadLightData;",
            at = @At("RETURN"), remap = false, require = 0)
    private void legacyconnector$cornerLight(@Coerce Object context, @Coerce Object lighter, net.minecraft.core.Direction cullFace, @Coerce Object quad,
            CallbackInfoReturnable<Object> cir) {
        if (context instanceof DrawnBlock block) EmbeddiumCornerLight.light(lighter, quad, cir.getReturnValue(), block);
    }
}
