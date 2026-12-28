package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import legacyconnector.v1_21_1.net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_16_5.migrate.ClientCalls1165;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** A mod's block without a chunk layer is drawn once where the game draws a single block ({@link ClientCalls1165#drawnAlone}). */
@Mixin(BlockRenderDispatcher.class)
public abstract class BlockRenderDispatcherNoLayer1182Mixin {
    @Shadow @Final private ModelBlockRenderer modelRenderer;
    @Shadow @Final private BlockColors blockColors;

    @WrapOperation(method = "renderSingleBlock(Lnet/minecraft/world/level/block/state/BlockState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/rendertype/RenderType;)V",
            at = @At(value = "INVOKE", target = "Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;getRenderTypes(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/model/data/ModelData;)Llegacyconnector/v1_21_1/net/neoforged/neoforge/client/ChunkRenderTypeSet;"))
    private ChunkRenderTypeSet legacyconnector$drawOnce(BakedModel model, BlockState state, RandomSource random, ModelData data, Operation<ChunkRenderTypeSet> original,
            @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true, ordinal = 0) int light,
            @Local(argsOnly = true, ordinal = 1) int overlay, @Local(argsOnly = true) RenderType type) {
        ChunkRenderTypeSet types = original.call(model, state, random, data);
        if (types.isEmpty() && ClientCalls1165.drawnAlone(state)) {
            int color = blockColors.getColor(state, null, null, 0);
            modelRenderer.renderModel(pose.last(), buffers.getBuffer(type != null ? type : Sheets.cutoutBlockSheet()), state, model,
                    (color >> 16 & 255) / 255.0F, (color >> 8 & 255) / 255.0F, (color & 255) / 255.0F, light, overlay, data, null);
        }
        return types;
    }
}
