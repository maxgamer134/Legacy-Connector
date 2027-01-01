package org.kylebeep.legacyconnector.mixin.embeddium;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * PACK COMPAT (Embeddium 1.0, mod id "embeddium"; not legacy code): {@code SodiumDrawnAsMixin} at Embeddium's places for it. Embeddium asks the model for its
 * layers in the mesher itself and hands the state over with the place ({@code BlockRenderContext.update}), so both get the state the block is drawn as.
 */
@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.impl.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class EmbeddiumDrawnAsMixin {
    private static final String EXECUTE = "execute(Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildContext;Lorg/embeddedt/embeddium/impl/util/task/CancellationToken;)"
            + "Lorg/embeddedt/embeddium/impl/render/chunk/compile/ChunkBuildOutput;";

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/client/renderer/block/BlockModelShaper;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/resources/model/BakedModel;"),
            remap = false, require = 0)
    private BakedModel legacyconnector$drawnAsModel(BlockModelShaper models, BlockState state, Operation<BakedModel> original,
            @Local(ordinal = 0) BlockPos.MutableBlockPos pos, @Share("drawnAs") LocalRef<BlockState> drawn) {
        BlockState other = CoremodSitesBodies1122.BLOCK_STATE.listed() && pos != null ? CoremodSitesBodies1122.drawnAs(state, pos) : state;
        drawn.set(other);
        return original.call(models, other);
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/client/resources/model/BakedModel;getRenderTypes(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;"
                    + "Lnet/neoforged/neoforge/client/model/data/ModelData;)Lnet/neoforged/neoforge/client/ChunkRenderTypeSet;"),
            remap = false, require = 0)
    private ChunkRenderTypeSet legacyconnector$drawnAsLayers(BakedModel model, BlockState state, RandomSource random, ModelData data, Operation<ChunkRenderTypeSet> original,
            @Share("drawnAs") LocalRef<BlockState> drawn) {
        BlockState other = drawn.get();
        return original.call(model, other == null ? state : other, random, data);
    }

    @WrapOperation(method = EXECUTE, at = @At(value = "INVOKE", remap = false,
            target = "Lorg/embeddedt/embeddium/api/render/chunk/BlockRenderContext;update(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;"
                    + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/client/resources/model/BakedModel;JLnet/neoforged/neoforge/client/model/data/ModelData;"
                    + "Lnet/minecraft/client/renderer/RenderType;)V"),
            remap = false, require = 0)
    private void legacyconnector$drawnAsState(@Coerce Object context, BlockPos pos, BlockPos origin, BlockState state, BakedModel model, long seed, ModelData data,
            RenderType layer, Operation<Void> original, @Share("drawnAs") LocalRef<BlockState> drawn) {
        BlockState other = drawn.get();
        original.call(context, pos, origin, other == null ? state : other, model, seed, data, layer);
    }
}
