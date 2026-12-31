package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderChunkRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesR8B1122.TILE_FOUND}, {@code POST_RENDER}, {@code BLOCKS_DONE}, {@code UPLOAD}): 1.12.2 coremods see each
 * tile entity of a chunk being compiled and the end of its blocks ({@code RenderChunk.rebuildChunk}), each compiled layer before its buffer is finished
 * ({@code RenderChunk.postRenderBlocks}) and before it is uploaded ({@code ChunkRenderDispatcher.uploadChunk}), and add geometry to it. 1.21's
 * {@code SectionCompiler.compile} asks for the block entities in its block loop, then walks its map of started layers to build their meshes: the layer places
 * run right before that walk. Only for a compile of a known section (see {@link RebuildTaskHook1122r8BMixin}); Sodium's own
 * meshing task has the same places in {@code SodiumMeshingHooks1122Mixin}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerHook1122r8BMixin {
    @Shadow
    private BufferBuilder getOrBeginLayer(Map<RenderType, BufferBuilder> bufferLayers, SectionBufferBuilderPack sectionBufferBuilderPack, RenderType renderType) {
        throw new AssertionError();
    }

    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"), require = 0)
    private BlockEntity legacyconnector$coremodR8BlockEntity(RenderChunkRegion region, BlockPos pos, Operation<BlockEntity> original) {
        BlockEntity be = original.call(region, pos);
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.blockEntity(be);
        return be;
    }

    /** The layer loop begins: every block is in its layer. */
    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderChunkRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;entrySet()Ljava/util/Set;"), require = 0)
    private Set<?> legacyconnector$coremodR8LayersFilled(Map<RenderType, BufferBuilder> layers, Operation<Set<?>> original, @Local(argsOnly = true) SectionPos pos,
            @Local(argsOnly = true) SectionBufferBuilderPack buffers) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.layersFilled(layers, pos, type -> getOrBeginLayer(layers, buffers, type));
        return original.call(layers);
    }
}
