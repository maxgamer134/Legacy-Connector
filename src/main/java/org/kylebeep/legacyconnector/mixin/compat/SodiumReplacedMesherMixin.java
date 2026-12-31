package org.kylebeep.legacyconnector.mixin.compat;

import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.compat.SodiumLevel;
import org.kylebeep.legacyconnector.v1_12_2.client.MeshReplaced1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * PACK COMPAT (Sodium 0.8, mod id "sodium"; not legacy code): Sodium compiles chunks itself ({@code ChunkBuilderMeshingTask.execute} hands each block's model
 * to {@code BlockRenderer.renderModel}), so a block renderer an old mod put into {@code Minecraft.blockRenderDispatcher} is asked here
 * ({@link MeshReplaced1122}). One read for a block until a mod has replaced the renderer; does nothing without Sodium.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.render.chunk.compile.pipeline.BlockRenderer", remap = false)
public abstract class SodiumReplacedMesherMixin {
    @ModifyVariable(method = "renderModel(Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)V",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 0)
    private BakedModel legacyconnector$replacedMesher(BakedModel model, BakedModel same, BlockState state, BlockPos pos, BlockPos origin) {
        return MeshReplaced1122.active() ? MeshReplaced1122.of(model, SodiumLevel.of(this), pos, state) : model;
    }
}
