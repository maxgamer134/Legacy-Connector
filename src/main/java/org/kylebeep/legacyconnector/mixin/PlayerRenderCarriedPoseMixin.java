package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.kylebeep.legacyconnector.core.client.CarriedPoses;
import org.spongepowered.asm.mixin.Mixin;

/** The matrix a 1.7.10 or 1.12.2 handler of {@code RenderPlayerEvent.Pre} left: that event comes before the living renderer's own draw ({@link CarriedPoses}). */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRenderCarriedPoseMixin {
    @WrapMethod(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void legacyconnector$carriedPlayerPose(AbstractClientPlayer player, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            Operation<Void> original) {
        Object draw = CarriedPoses.open(pose, player);
        try {
            original.call(player, yaw, partialTick, pose, buffers, light);
        } finally {
            CarriedPoses.close(draw);
        }
    }
}
