package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Client: the game's chunk compiler draws a block with {@code renderBatched}, which looks the model of its state up by itself. Where a 1.12.2 mod's block
 * renderer has drawn the block that is the mod's ({@link MeshReplaced1122#drawing}). One read for a block until a mod has replaced the renderer.
 */
@Mixin(BlockRenderDispatcher.class)
public abstract class BlockRenderDispatcherReplacedMesher1122Mixin {
    @WrapOperation(method = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;getBlockModel(Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/client/resources/model/BakedModel;"), require = 0)
    private BakedModel legacyconnector$replacedMesher(BlockRenderDispatcher self, BlockState state, Operation<BakedModel> original) {
        return MeshReplaced1122.drawn(original.call(self, state));
    }
}
