package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.kylebeep.legacyconnector.compat.fusion.FusionModelParts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium", with a translated Fusion 1.3): {@code SodiumModelPartsMixin} at Embeddium's place for it, the one call that draws a block's model. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class EmbeddiumModelPartsMixin {
    private static final String EXECUTE = "execute(Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildContext;Lorg/embeddedt/embeddium/impl/util/task/CancellationToken;)"
            + "Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildOutput;";

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/embeddedt/embeddium/impl/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lorg/embeddedt/embeddium/api/render/chunk/BlockRenderContext;"
                    + "Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildBuffers;)V"), remap = false, require = 0)
    private void legacyconnector$parts(@Coerce Object renderer, @Coerce Object context, @Coerce Object buffers, Operation<Void> original) {
        if (!(context instanceof DrawnBlock block) || !FusionModelParts.renderInContext(block, () -> original.call(renderer, context, buffers))) {
            original.call(renderer, context, buffers);
        }
    }
}
