package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122}): 1.12.2 coremods posed and drew over the first person arm (RenderPlayer.renderLeftArm /
 * renderRightArm) and replaced the arc cosine of the elytra roll (RenderPlayer.applyRotations). Here the same hooks reach vanilla's player renderer.
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererRender1122Mixin {
    private static final String HAND = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;renderHand(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/model/geom/ModelPart;"
            + "Lnet/minecraft/client/model/geom/ModelPart;)V";

    @WrapOperation(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;acos(D)D"), require = 0)
    private double legacyconnector$coremodRender1122RollAcos(double cosine, Operation<Double> original) {
        if (!CoremodSitesRender1122.PLAYER_ROLL_ACOS.listed()) return original.call(cosine);
        return CoremodSitesRender1122.rollAcos(cosine);
    }

    @Inject(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/PlayerModel;setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodRender1122ArmPosed(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, ModelPart arm,
            ModelPart sleeve, CallbackInfo ci) {
        if (!CoremodSitesRender1122.RIGHT_ARM_POSED.listed() && !CoremodSitesRender1122.LEFT_ARM_POSED.listed()) return;
        PlayerModel<?> model = ((PlayerRenderer) (Object) this).getModel();
        if (model != null) CoremodSitesRender1122.armPosed(model, player, arm == model.rightArm);
    }

    @Inject(method = "renderRightHand", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodPlayer1122RightArm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo ci) {
        if (CoremodSitesPlayer1122.RIGHT_ARM_START.listed() && CoremodSitesPlayer1122.arm(player, pose, buffers, light, true)) ci.cancel();
    }

    @Inject(method = "renderLeftHand", at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodPlayer1122LeftArm(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo ci) {
        if (CoremodSitesPlayer1122.LEFT_ARM_START.listed() && CoremodSitesPlayer1122.arm(player, pose, buffers, light, false)) ci.cancel();
    }

    @Inject(method = "renderRightHand", at = @At(value = "INVOKE", target = HAND, shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodRender1122RightArmDrawn(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo ci) {
        if (CoremodSitesRender1122.RIGHT_ARM_DRAWN.listed()) CoremodSitesRender1122.armDrawn(player, pose, buffers, light, true);
    }

    @Inject(method = "renderLeftHand", at = @At(value = "INVOKE", target = HAND, shift = At.Shift.AFTER), require = 0)
    private void legacyconnector$coremodRender1122LeftArmDrawn(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, CallbackInfo ci) {
        if (CoremodSitesRender1122.LEFT_ARM_DRAWN.listed()) CoremodSitesRender1122.armDrawn(player, pose, buffers, light, false);
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodBodies1122Turned(AbstractClientPlayer player, PoseStack pose, float bob, float bodyYaw, float partialTick, float scale,
            CallbackInfo ci) {
        if (CoremodSitesBodies1122.PLAYER_TURNED.listed()) CoremodSitesBodies1122.playerTurned(player, pose, partialTick);
    }

    @Inject(method = "setModelProperties", at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodBodies1122Parts(AbstractClientPlayer player, CallbackInfo ci) {
        if (CoremodSitesBodies1122.PLAYER_PARTS.listed()) CoremodSitesBodies1122.playerParts(((PlayerRenderer) (Object) this).getModel(), player);
    }

    @WrapOperation(method = "renderHand", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/model/geom/ModelPart;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;II)V"), require = 0)
    private void legacyconnector$coremodBodies1122ArmColor(ModelPart part, PoseStack pose, VertexConsumer vertices, int light, int overlay, Operation<Void> original,
            @Local(argsOnly = true) AbstractClientPlayer player, @Local(argsOnly = true) MultiBufferSource buffers, @Local(argsOnly = true, ordinal = 0) ModelPart arm) {
        if (CoremodSitesBodies1122.RIGHT_ARM_COLOR.listed() || CoremodSitesBodies1122.LEFT_ARM_COLOR.listed()) {
            if (part == arm) CoremodSitesBodies1122.armColored(player, pose, buffers, light, arm == ((PlayerRenderer) (Object) this).getModel().rightArm);
            int color = CoremodSitesBodies1122.armColor();
            if (color != -1) {
                part.render(pose, vertices, light, overlay, color);
                return;
            }
        }
        original.call(part, pose, vertices, light, overlay);
    }
}
