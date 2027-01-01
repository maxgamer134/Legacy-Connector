package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesRender1122.ENTITY_DRAW}): 1.12.2 coremods were told of every entity drawn (RenderManager.renderEntity).
 * Here vanilla's entity dispatcher tells them of the modern entities it draws. A no-op without such hooks.
 */
@CoremodHook
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherRender1122Mixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/Entity;DDDFFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRender1122EntityDraw(Entity entity, double x, double y, double z, float yaw, float partialTick, PoseStack pose,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (CoremodSitesRender1122.ENTITY_DRAW.listed()) CoremodSitesRender1122.entityDraw(entity);
        if ((CoremodSitesBodies1122.ENTITY_HIDDEN.listed() || CoremodSitesBodies1122.RENDERER.listed())
                && CoremodSitesBodies1122.entityTaken(entity, x, y, z, yaw, partialTick, pose, buffers, light)) ci.cancel();
    }
}
