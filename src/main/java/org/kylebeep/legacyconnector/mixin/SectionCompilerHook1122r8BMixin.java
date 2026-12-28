package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import java.util.Map;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.core.SectionPos;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesR8B1122.POST_RENDER}, {@code UPLOAD}): 1.12.2 coremods see each compiled chunk layer before its
 * buffer is finished ({@code RenderChunk.postRenderBlocks}) and before it is uploaded ({@code ChunkRenderDispatcher.uploadChunk}), and add geometry to
 * it; 1.21's {@code SectionCompiler.compile} builds each started layer's mesh there. Only for a compile of a known section (see
 * {@link RebuildTaskHook1122r8BMixin}); with Sodium the vanilla compile does not run and nothing fires. A no-op without such a hook.
 */
@CoremodHook
@Mixin(SectionCompiler.class)
public abstract class SectionCompilerHook1122r8BMixin {
    /** The layer loop takes the render type of the layer it builds next. */
    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Ljava/util/Map$Entry;getKey()Ljava/lang/Object;"), require = 0)
    private Object legacyconnector$coremodR8LayerType(Map.Entry<?, ?> entry, Operation<Object> original) {
        Object key = original.call(entry);
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.layerType(key);
        return key;
    }

    @WrapOperation(method = "compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferBuilder;build()Lcom/mojang/blaze3d/vertex/MeshData;"), require = 0)
    private MeshData legacyconnector$coremodR8LayerBuilt(BufferBuilder builder, Operation<MeshData> original, @Local(argsOnly = true) SectionPos pos) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.layerBuilt(builder, pos);
        return original.call(builder);
    }
}
