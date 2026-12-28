package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.List;
import net.minecraft.client.renderer.SectionBufferBuilderPack;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.client.renderer.chunk.SectionCompiler;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.SectionPos;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook sites (generic, {@code CoremodSitesR8B1122.POST_RENDER}, {@code UPLOAD}): tells the compile places which section this thread's
 * {@code SectionCompiler.compile} builds (1.21's rebuild task reads the section's vertex sorting right before it compiles) and when that compile ended.
 * The layer places themselves are in {@link SectionCompilerHook1122r8BMixin}. A no-op without such a hook.
 */
@CoremodHook
@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$RebuildTask")
public abstract class RebuildTaskHook1122r8BMixin {
    @WrapOperation(method = "doTask", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;createVertexSorting()Lcom/mojang/blaze3d/vertex/VertexSorting;"),
            require = 0)
    private VertexSorting legacyconnector$coremodR8CompileSection(SectionRenderDispatcher.RenderSection section, Operation<VertexSorting> original) {
        if (CoremodSitesR8B1122.COMPILE) CoremodSitesR8B1122.compileStarts(section);
        return original.call(section);
    }

    @WrapOperation(method = "doTask", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionCompiler;compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;Ljava/util/List;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"),
            require = 0)
    private SectionCompiler.Results legacyconnector$coremodR8Compile(SectionCompiler compiler, SectionPos pos, RenderSectionRegion region, VertexSorting sorting,
            SectionBufferBuilderPack buffers, List<?> renderers, Operation<SectionCompiler.Results> original) {
        if (!CoremodSitesR8B1122.COMPILE) return original.call(compiler, pos, region, sorting, buffers, renderers);
        boolean finished = false;
        try {
            SectionCompiler.Results results = original.call(compiler, pos, region, sorting, buffers, renderers);
            finished = true;
            return results;
        } finally {
            CoremodSitesR8B1122.compileEnds(finished);
        }
    }
}
