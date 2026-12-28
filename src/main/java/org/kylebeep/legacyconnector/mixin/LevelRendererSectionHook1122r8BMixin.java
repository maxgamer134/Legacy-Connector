package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.opengl.Uniform;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8B1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Coremod hook site (generic, {@code CoremodSitesR8B1122.PRE_RENDER}): 1.12.2 coremods run code before each chunk layer is drawn and move the chunk
 * ({@code ChunkRenderContainer.preRenderChunk}); 1.21's {@code LevelRenderer.renderSectionLayer} sets each section's chunk offset there. The section is
 * taken where its origin is read, the offset (and, for more than a translation, the pass's model-view matrix) is changed where it is set, and a changed
 * matrix is put back where the loop resets the offset. With Sodium this method does not draw the sections and nothing fires. A no-op without such a hook.
 */
@CoremodHook
// Priority above the default 1000: a performance renderer may @Overwrite this method at the default priority, and Mixin refuses (a fatal
// error, the game does not start) an injector into a method another mixin of equal or higher priority merged; applied after it, the injector
// finds nothing in the replacement body (require = 0) and the hook simply does not run there.
@Mixin(value = LevelRenderer.class, priority = 1500)
public abstract class LevelRendererSectionHook1122r8BMixin {
    @WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getOrigin()Lnet/minecraft/core/BlockPos;"), require = 0)
    private BlockPos legacyconnector$coremodR8SectionDrawn(SectionRenderDispatcher.RenderSection section, Operation<BlockPos> original) {
        if (CoremodSitesR8B1122.PRE_RENDER.listed()) CoremodSitesR8B1122.drawing(section);
        return original.call(section);
    }

    @WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/Uniform;set(FFF)V", ordinal = 0), require = 0)
    private void legacyconnector$coremodR8SectionOffset(Uniform uniform, float x, float y, float z, Operation<Void> original,
            @Local(argsOnly = true, ordinal = 0) Matrix4f modelView) {
        if (!CoremodSitesR8B1122.PRE_RENDER.listed()) {
            original.call(uniform, x, y, z);
            return;
        }
        float[] offset = CoremodSitesR8B1122.sectionOffset(x, y, z, modelView);
        original.call(uniform, offset[0], offset[1], offset[2]);
    }

    @WrapOperation(method = "renderSectionLayer", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/opengl/Uniform;set(FFF)V", ordinal = 1), require = 0)
    private void legacyconnector$coremodR8SectionsDrawn(Uniform uniform, float x, float y, float z, Operation<Void> original,
            @Local(argsOnly = true, ordinal = 0) Matrix4f modelView) {
        original.call(uniform, x, y, z);
        if (CoremodSitesR8B1122.PRE_RENDER.listed()) CoremodSitesR8B1122.sectionsDrawn(modelView);
    }
}
