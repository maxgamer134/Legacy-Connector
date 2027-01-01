package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Coremod hook site (generic, {@code CoremodSitesBodies1122.BLOCK_STATE}): 1.12.2 coremods put another state in the place of the one
 * {@code BlockRendererDispatcher.renderBlock} was called with. A no-op without such a hook.
 */
@CoremodHook
@Mixin(BlockRenderDispatcher.class)
public abstract class BlockRenderDispatcherBodies1122Mixin {
    @ModifyVariable(method = "renderBatched(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;"
            + "Lnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V", at = @At("HEAD"), argsOnly = true, require = 0)
    private BlockState legacyconnector$coremodBodies1122State(BlockState state, @Local(argsOnly = true) BlockPos pos) {
        return CoremodSitesBodies1122.BLOCK_STATE.listed() ? CoremodSitesBodies1122.drawnAs(state, pos) : state;
    }
}
