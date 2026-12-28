package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesShader;
import org.kylebeep.legacyconnector.v1_7_10.client.SectionLists;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site of 1.7.10's terrain display-list call (generic, {@link CoremodSitesShader#WORLD_LISTS}): each section's vertex buffer draw in
 * vanilla's {@code renderSectionLayer} is offered to the hooks as one list id ({@link SectionLists}). No-op without such hooks.
 */
@CoremodHook
// Priority above the default 1000: a performance renderer may @Overwrite this method at the default priority, and Mixin refuses (a fatal
// error, the game does not start) an injector into a method another mixin of equal or higher priority merged; applied after it, the injector
// finds nothing in the replacement body (require = 0) and the hook simply does not run there.
@Mixin(value = LevelRenderer.class, priority = 1500)
public abstract class ClientWorldListsHookMixin {
    @Unique private static RenderType legacyconnector$layer;
    @Unique private static double legacyconnector$camX, legacyconnector$camY, legacyconnector$camZ;
    @Unique private static Matrix4f legacyconnector$frustum, legacyconnector$projection;
    @Unique private static BlockPos legacyconnector$origin;

    @Inject(method = "renderSectionLayer(Lnet/minecraft/client/renderer/rendertype/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", at = @At("HEAD"),
            require = 0)
    private void legacyconnector$coremodSectionLayer(RenderType type, double x, double y, double z, Matrix4f frustum, Matrix4f projection,
            CallbackInfo ci) {
        legacyconnector$layer = type;
        legacyconnector$camX = x;
        legacyconnector$camY = y;
        legacyconnector$camZ = z;
        legacyconnector$frustum = frustum;
        legacyconnector$projection = projection;
    }

    @WrapOperation(method = "renderSectionLayer(Lnet/minecraft/client/renderer/rendertype/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSection;getOrigin()Lnet/minecraft/core/BlockPos;"),
            require = 0)
    private BlockPos legacyconnector$coremodSectionOrigin(SectionRenderDispatcher.RenderSection section, Operation<BlockPos> original) {
        BlockPos origin = original.call(section);
        legacyconnector$origin = origin;
        return origin;
    }

    @WrapOperation(method = "renderSectionLayer(Lnet/minecraft/client/renderer/rendertype/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/VertexBuffer;draw()V"), require = 0)
    private void legacyconnector$coremodSectionDraw(VertexBuffer buffer, Operation<Void> original) {
        BlockPos o = legacyconnector$origin;
        if (o == null || legacyconnector$frustum == null || !CoremodSitesShader.WORLD_LISTS.active()) {
            original.call(buffer);
            return;
        }
        int id = SectionLists.begin(buffer, () -> original.call(buffer), legacyconnector$frustum, legacyconnector$projection,
                (float) (o.getX() - legacyconnector$camX), (float) (o.getY() - legacyconnector$camY), (float) (o.getZ() - legacyconnector$camZ),
                legacyconnector$layer == legacyconnector.v1_21_1.net.neoforged.neoforge.client.RenderTypeHelper.translucent());
        try {
            if (!CoremodSitesShader.sectionDrawn(id)) original.call(buffer);
        } finally {
            SectionLists.end();
            legacyconnector$origin = null;
        }
    }
}
