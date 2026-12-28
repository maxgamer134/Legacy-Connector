package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.ListModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.BoatRenderer;
import net.minecraft.world.entity.vehicle.boat.Boat;
import org.kylebeep.legacyconnector.v1_16_5.migrate.BoatModels1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.16's boat renderer drew every boat with its one {@code model}; 1.21.1's holds a model per boat type. The renderer remembers the model of the boat it
 * is drawing, which a 1.16 read of {@code model} during that draw gets ({@link BoatModels1165}).
 */
@Mixin(BoatRenderer.class)
public abstract class BoatRendererLegacyModelMixin implements BoatModels1165.Drawing {
    @Unique
    private ListModel<Boat> legacyconnector$drawing;

    @Inject(method = "render(Lnet/minecraft/world/entity/vehicle/boat/Boat;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"))
    private void legacyconnector$remember(Boat boat, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        legacyconnector$drawing = ((BoatRenderer) (Object) this).getModelWithLocation(boat).getSecond();
    }

    @Override
    public ListModel<Boat> legacyconnector$drawing() {
        return legacyconnector$drawing;
    }
}
