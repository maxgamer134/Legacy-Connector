package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import java.util.SortedSet;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.BlockDestructionProgress;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesChunk1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122;
import org.kylebeep.legacyconnector.v1_12_2.client.TintedGlint1122;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic) in 1.21's world pass:
 * <ul>
 * <li>{@code CoremodSitesR8A1122.BLOCK_DAMAGE}: 1.12.2 coremods draw (or hide) the cracks of a block being broken at the start of
 * BlockRendererDispatcher.renderBlockDamage, or before RenderGlobal calls it ({@code CoremodSitesChunk1122.CRACKS_ASKED}); 1.21's crack pass draws each block's cracks with renderBreakingTexture, which is left out when a hook
 * took them.</li>
 * <li>{@code CoremodSitesR8A1122.GLINT_TINT}: the tinted glint types are drawn right after the vanilla glint types they copy.</li>
 * </ul>
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(LevelRenderer.class)
public abstract class LevelRendererHook1122r8AMixin {
    @Shadow @Final private Long2ObjectMap<SortedSet<BlockDestructionProgress>> destructionProgress;

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/block/BlockRenderDispatcher;renderBreakingTexture(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/BlockAndTintGetter;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Lnet/neoforged/neoforge/client/model/data/ModelData;)V"),
            require = 0)
    private void legacyconnector$coremodBlockDamage(BlockRenderDispatcher dispatcher, BlockState state, BlockPos pos, BlockAndTintGetter level, PoseStack pose,
            VertexConsumer consumer, ModelData data, Operation<Void> original) {
        if (CoremodSitesR8A1122.BLOCK_DAMAGE.listed() && CoremodSitesR8A1122.BLOCK_DAMAGE.active()
                || CoremodSitesChunk1122.CRACKS_ASKED.listed() && CoremodSitesChunk1122.CRACKS_ASKED.active()) {
            SortedSet<BlockDestructionProgress> progress = destructionProgress == null ? null : destructionProgress.get(pos.asLong());
            int stage = progress == null || progress.isEmpty() ? -1 : progress.last().getProgress();
            if (CoremodSitesR8A1122.blockDamageTaken(state, pos, level, stage, pose)) return;
        }
        original.call(dispatcher, state, pos, level, pose, consumer, data);
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endBatch(Lnet/minecraft/client/renderer/RenderType;)V"), require = 0)
    private void legacyconnector$coremodGlintTintFlush(MultiBufferSource.BufferSource source, RenderType type, Operation<Void> original) {
        original.call(source, type);
        if (CoremodSitesR8A1122.GLINT_TINT.listed() || org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.GLINT_RED.listed()
                || org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.GLINT_GREEN.listed()
                || org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.GLINT_BLUE.listed()) TintedGlint1122.endBatch(source, type);
    }
}
