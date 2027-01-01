package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122}): 1.12.2 coremods posed the biped model (ModelBiped.setRotationAngles and render), turned
 * and scaled living models with GL calls (RenderLivingBase.applyRotations and prepareScale). Here the same hooks reach vanilla's own living renderer:
 * the player pose through the legacy player model, rotations and scale on the render pose. A no-op without such hooks.
 */
@CoremodHook
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererRender1122Mixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/LivingEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;setupAnim(Lnet/minecraft/world/entity/Entity;FFFFF)V"), require = 0)
    private void legacyconnector$coremodRender1122Pose(EntityModel<?> model, Entity entity, float swing, float amount, float age, float yaw, float pitch,
            Operation<Void> original) {
        original.call(model, entity, swing, amount, age, yaw, pitch);
        if ((CoremodSitesRender1122.BIPED_ANGLES.listed() || CoremodSitesRender1122.BIPED_POINTS.listed() || CoremodSitesRender1122.BIPED_RENDER.listed()
                || CoremodSitesRender1122.ANGLES_SWAPPED || CoremodSitesRender1122.RENDER_SWAPPED)
                && entity instanceof AbstractClientPlayer player && model instanceof PlayerModel<?> body) {
            CoremodSitesRender1122.playerPosed(body, player, swing, amount, age, yaw, pitch);
        } else if (CoremodSitesRender1122.BIPED_ANGLES.listed() && entity instanceof AbstractClientPlayer player && model instanceof HumanoidModel<?> humanoid) {
            // mobs: HumanoidModelPose1122Mixin and VexModelPose1122Mixin
            CoremodSitesBodies1122.mobPosed(humanoid, player, swing, amount, age, yaw, pitch);
        }
    }

    /** A coremod replaced the player model's {@code render} (Render Player API): the body is drawn through it. */
    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"), require = 0)
    private void legacyconnector$coremodRender1122Body(EntityModel<?> model, PoseStack pose, VertexConsumer vertices, int light, int overlay, int color,
            Operation<Void> original, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) MultiBufferSource buffers, @Local RenderType type) {
        if (CoremodSitesRender1122.RENDER_SWAPPED && entity instanceof AbstractClientPlayer player && model instanceof PlayerModel<?> body) {
            // what the coremod's mods draw first may end the batch the vertices belong to: the buffer is asked for again
            CoremodSitesRender1122.playerBody(body, player, pose, buffers, light, overlay,
                    () -> original.call(model, pose, buffers.getBuffer(type), light, overlay, color));
            return;
        }
        original.call(model, pose, vertices, light, overlay, color);
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V",
            shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodRender1122ModelDrawn(CallbackInfo ci, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) PoseStack pose,
            @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true) int light) {
        if (CoremodSitesRender1122.BIPED_RENDER.listed() && entity instanceof AbstractClientPlayer player) {
            CoremodSitesRender1122.playerModelDrawn(player, pose, buffers, light);
        }
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;scale(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;F)V"),
            require = 0)
    private void legacyconnector$coremodRender1122Scale(CallbackInfo ci, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) PoseStack pose,
            @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true) int light) {
        if (CoremodSitesRender1122.PREPARE_SCALE.listed()) CoremodSitesRender1122.prepareScale(entity, pose, buffers, light);
    }

    @Inject(method = "setupRotations", at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodRender1122RotationsStart(LivingEntity entity, PoseStack pose, float bob, float bodyYaw, float partialTick, float scale,
            CallbackInfo ci) {
        if (CoremodSitesRender1122.ROTATIONS_START.listed()) CoremodSitesRender1122.rotations(entity, pose, partialTick, false);
    }

    @Inject(method = "setupRotations", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodRender1122RotationsEnd(LivingEntity entity, PoseStack pose, float bob, float bodyYaw, float partialTick, float scale,
            CallbackInfo ci) {
        if (CoremodSitesRender1122.ROTATIONS_END.listed()) CoremodSitesRender1122.rotations(entity, pose, partialTick, true);
    }

    /** The step down to the feet is the last thing before the walk animation is read. */
    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", shift = At.Shift.AFTER),
            slice = @org.spongepowered.asm.mixin.injection.Slice(from = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/entity/LivingEntityRenderer;scale(Lnet/minecraft/world/entity/LivingEntity;Lcom/mojang/blaze3d/vertex/PoseStack;F)V")),
            require = 0)
    private void legacyconnector$coremodBodies1122Scaled(CallbackInfo ci, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) PoseStack pose,
            @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true) int light) {
        if (CoremodSitesBodies1122.SCALED.listed() || CoremodSitesBodies1122.SCALED_SEEN.listed()) CoremodSitesBodies1122.scaled(entity, pose, buffers, light);
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/EntityModel;renderToBuffer(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;III)V"), require = 0)
    private void legacyconnector$coremodBodies1122BipedStart(CallbackInfo ci, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) PoseStack pose,
            @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true) int light) {
        if (CoremodSitesBodies1122.BIPED_START.listed() && ((LivingEntityRenderer<?, ?>) (Object) this).getModel() instanceof HumanoidModel<?>) {
            CoremodSitesBodies1122.bipedStart(entity, pose, buffers, light);
        }
    }
}
