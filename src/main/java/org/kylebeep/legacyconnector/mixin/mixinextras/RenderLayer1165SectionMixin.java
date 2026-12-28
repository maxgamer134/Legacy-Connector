package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import legacyconnector.v1_21_1.net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36's {@code MinecraftForgeClient.getRenderLayer()} during a section compile: Forge 36's chunk rebuild set the layer it was building before
 * drawing a block's or fluid's part of it. 1.21.1 draws each block once per render type of its model ({@code renderBatched}) and each fluid into its
 * own layer ({@code renderLiquid}): the layer is set around those draws and put back after.
 */
@Mixin(SectionCompiler.class)
public abstract class RenderLayer1165SectionMixin {
    private static final String COMPILE = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;"
            + "Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)"
            + "Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;";

    @WrapOperation(method = COMPILE, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderBatched("
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;"
            + "Lnet/neoforged/neoforge/model/data/ModelData;Lnet/minecraft/client/renderer/rendertype/RenderType;)V"), require = 0)
    private void legacyconnector$layerOfBlock(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
            VertexConsumer buffer, boolean checkSides, RandomSource random, ModelData data, RenderType layer, Operation<Void> original) {
        RenderType before = Render1165.enterRenderLayer(layer);
        try {
            original.call(dispatcher, state, pos, level, pose, buffer, checkSides, random, data, layer);
        } finally {
            Render1165.setRenderLayer(before);
        }
    }

    @WrapOperation(method = COMPILE, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderLiquid("
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/VertexConsumer;"
            + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;)V"), require = 0)
    private void legacyconnector$layerOfFluid(BlockRenderDispatcher dispatcher, BlockPos pos, BlockAndTintGetter level, VertexConsumer buffer,
            BlockState state, FluidState fluid, Operation<Void> original) {
        // the layer the compile picked for this fluid's buffer two lines above (a pure lookup)
        RenderType before = Render1165.enterRenderLayer(ItemBlockRenderTypes.getRenderLayer(fluid));
        try {
            original.call(dispatcher, pos, level, buffer, state, fluid);
        } finally {
            Render1165.setRenderLayer(before);
        }
    }
}
