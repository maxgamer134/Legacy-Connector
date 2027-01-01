package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.core.client.CarriedPoses;
import org.spongepowered.asm.mixin.Mixin;

/** The matrix a 1.7.10 handler of {@code RenderLivingEvent.Pre} left ends with the draw it was left for ({@link CarriedPoses}). */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingRenderCarriedPoseMixin1710 {
    @WrapMethod(method = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void legacyconnector$carriedPose(LivingEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            Operation<Void> original) {
        Object draw = CarriedPoses.open(pose, entity);
        try {
            original.call(entity, yaw, partialTick, pose, buffers, light);
        } finally {
            CarriedPoses.close(draw);
        }
    }
}
