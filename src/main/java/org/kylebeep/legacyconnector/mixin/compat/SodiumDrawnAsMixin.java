package org.kylebeep.legacyconnector.mixin.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium meshes sections without the game's {@code BlockRenderDispatcher.renderBatched}, where a
 * 1.12.2 coremod is asked which state a block is drawn as ({@code CoremodSitesBodies1122.BLOCK_STATE}). Its mesher ({@code ChunkBuilderMeshingTask.execute})
 * asks here, once for a block, before it looks up the model; what else the block does (fluid, block entity, culling of its neighbours) stays its own, as there.
 * One read for a block without such a hook; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask", remap = false)
public abstract class SodiumDrawnAsMixin {
    private static final String EXECUTE = "execute(Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildContext;Lnet/caffeinemc/mods/sodium/client/util/task/CancellationToken;)"
            + "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/ChunkBuildOutput;";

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
            target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/compile/pipeline/BlockRenderer;renderModel(Lnet/minecraft/client/resources/model/BakedModel;"
                    + "Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V"),
            remap = false, require = 0)
    private void legacyconnector$drawnAsState(@Coerce Object renderer, BakedModel model, BlockState state, BlockPos pos, BlockPos origin, Operation<Void> original,
            @Share("drawnAs") LocalRef<BlockState> drawn) {
        BlockState other = drawn.get();
        original.call(renderer, model, other == null ? state : other, pos, origin);
    }
}
