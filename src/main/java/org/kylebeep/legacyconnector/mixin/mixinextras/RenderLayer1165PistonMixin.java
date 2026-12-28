package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.neoforged.neoforge.client.ClientHooks;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.model.data.ModelData;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36's {@code MinecraftForgeClient.getRenderLayer()} while drawing a block moved by a piston: Forge 36's ForgeHooksClient.renderPistonMovedBlocks drew it once per chunk layer with that layer set; NeoForge's ClientHooks method draws it once per render type of its model. The layer (the model's render type, before the moving-block
 * variant) is set around each draw and put back after.
 */
@Mixin(ClientHooks.class)
public abstract class RenderLayer1165PistonMixin {
    @WrapOperation(method = "renderPistonMovedBlocks", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/ModelBlockRenderer;tesselateBlock("
            + "Lnet/minecraft/client/renderer/block/BlockAndTintGetter;Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;"
            + "Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;"
            + "JILnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/rendertype/RenderType;)V"), require = 0)
    private static void legacyconnector$layerOfMovingBlock(ModelBlockRenderer renderer, BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack pose, VertexConsumer buffer, boolean checkSides, RandomSource random, long seed, int overlay, ModelData data, RenderType layer,
            Operation<Void> original) {
        RenderType before = Render1165.enterRenderLayer(layer);
        try {
            original.call(renderer, level, model, state, pos, pose, buffer, checkSides, random, seed, overlay, data, layer);
        } finally {
            Render1165.setRenderLayer(before);
        }
    }
}
