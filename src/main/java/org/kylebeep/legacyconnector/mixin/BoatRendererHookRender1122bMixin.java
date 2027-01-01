package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.entity.vehicle.Boat;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook site (generic, {@code CoremodSitesRender1122b.BOAT_PASS}): 1.12.2 coremods draw on a boat after its model ({@code RenderBoat.renderMultipass},
 * the end of 1.21's {@code BoatRenderer.render}). The shim's own {@code RenderBoat} calls the site for a mod's boats only. A no-op without such a hook.
 */
@CoremodHook
@Mixin(BoatRenderer.class)
public abstract class BoatRendererHookRender1122bMixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/vehicle/Boat;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"), require = 0)
    private void legacyconnector$coremodBoatDrawn(Boat boat, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (CoremodSitesRender1122b.BOAT_PASS.listed()) CoremodSitesRender1122b.boatDrawn(boat, partialTick, pose, buffers, light);
    }
}
