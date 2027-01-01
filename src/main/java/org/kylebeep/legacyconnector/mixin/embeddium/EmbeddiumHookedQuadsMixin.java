package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.compat.DrawnBlock;
import org.kylebeep.legacyconnector.v1_18_2.migrate.HookedQuads1182;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumHookedQuadsMixin} at Embeddium's place for it. */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class EmbeddiumHookedQuadsMixin {
    @Unique private DrawnBlock legacyconnector$drawn;

    @Inject(method = "renderModel(Lorg/embeddedt/embeddium/api/render/chunk/BlockRenderContext;Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildBuffers;)V",
            at = @At("HEAD"), remap = false, require = 0)
    private void legacyconnector$beginHooked(@Coerce Object context, @Coerce Object buffers, CallbackInfo ci) {
        legacyconnector$drawn = context instanceof DrawnBlock block ? block : null;
        HookedQuads1182.begin();
    }

    @WrapOperation(method = "getGeometry", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/client/resources/model/BakedModel;getQuads(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;"
                    + "Lnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)Ljava/util/List;"),
            remap = false, require = 0)
    private List<BakedQuad> legacyconnector$hookedQuads(BakedModel model, BlockState state, Direction side, RandomSource random, ModelData data, RenderType layer,
            Operation<List<BakedQuad>> original) {
        DrawnBlock block = legacyconnector$drawn;
        List<BakedQuad> hooked = block == null ? null : HookedQuads1182.quads(block.localSlice(), block.pos(), model, state, side, layer, data);
        return hooked != null ? hooked : original.call(model, state, side, random, data, layer);
    }
}
