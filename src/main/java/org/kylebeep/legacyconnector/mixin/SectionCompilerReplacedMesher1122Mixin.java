package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Client: a block renderer a 1.12.2 mod put into {@code Minecraft.blockRenderDispatcher} is asked for every block of a chunk ({@link MeshReplaced1122}). With
 * Sodium its own task compiles the chunks, which a compat mixin covers. One read for a block until a mod has replaced the renderer.
 */
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerReplacedMesher1122Mixin {
    /** The model of the block loop; the third BlockPos local in scope is the loop's position. */
    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/resources/model/BakedModel;"), require = 0)
    private BakedModel legacyconnector$replacedMesher(BlockRenderDispatcher self, BlockState state, Operation<BakedModel> original,
            @Local(argsOnly = true) RenderChunkRegion region, @Local(ordinal = 2) BlockPos pos) {
        return MeshReplaced1122.of(original.call(self, state), region, pos, state);
    }
}
