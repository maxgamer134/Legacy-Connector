package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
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
            @Local(argsOnly = true) RenderChunkRegion region, @Local(ordinal = 2) BlockPos pos, @Share("legacyconnector$drawn") LocalRef<BakedModel> drawn) {
        BakedModel own = original.call(self, state), model = MeshReplaced1122.of(own, region, pos, state);
        drawn.set(model == own ? null : model);
        return model;
    }

    /** {@code renderBatched} looks the model of the state up a second time ({@link BlockRenderDispatcherReplacedMesher1122Mixin}). */
    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V"), require = 0)
    private void legacyconnector$drawReplaced(BlockRenderDispatcher self, BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose, VertexConsumer buffer,
            boolean checkSides, RandomSource random, ModelData data, RenderType layer, Operation<Void> original, @Share("legacyconnector$drawn") LocalRef<BakedModel> drawn) {
        BakedModel model = drawn.get();
        if (model == null) original.call(self, state, pos, level, pose, buffer, checkSides, random, data, layer);
        else MeshReplaced1122.drawing(model, () -> original.call(self, state, pos, level, pose, buffer, checkSides, random, data, layer));
    }
}
