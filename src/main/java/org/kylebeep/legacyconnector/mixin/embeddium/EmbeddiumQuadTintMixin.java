package org.kylebeep.legacyconnector.mixin.embeddium;

import net.minecraft.client.renderer.block.model.BakedQuad;
import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.kylebeep.legacyconnector.compat.fusion.FusionQuadTint;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium", with a translated Fusion): {@code SodiumQuadTintMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class EmbeddiumQuadTintMixin {
    @Shadow @Final private int[] quadColors;

    @Inject(method = "getVertexColors(Lorg/embeddedt/embeddium/api/render/chunk/BlockRenderContext;Lorg/embeddedt/embeddium/impl/model/color/ColorProvider;"
            + "Lorg/embeddedt/embeddium/impl/model/quad/BakedQuadView;)[I", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
    private void legacyconnector$textureTint(@Coerce Object context, @Coerce Object provider, @Coerce Object quad, CallbackInfoReturnable<int[]> cir) {
        if (quad instanceof BakedQuad baked && baked.getTintIndex() == FusionQuadTint.TINT_INDEX && context instanceof DrawnBlock block
                && FusionQuadTint.colors(block, baked.getSprite(), quadColors)) {
            cir.setReturnValue(quadColors);
        }
    }
}
