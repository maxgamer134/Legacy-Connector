package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesView1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Coremod hook places of 1.12.2 in the drawn view ({@link CoremodSitesView1122}): field of view, tilt when hurt, bobbing, nausea, the frame before the HUD. No-ops without such hooks. */
@CoremodHook
@Mixin(GameRenderer.class)
public abstract class ViewDrawnHook1122Mixin {
    @Shadow
    private boolean panoramicMode;

    @ModifyExpressionValue(method = "tickFov", at = @At(value = "CONSTANT", args = "floatValue=1.0F", ordinal = 0), require = 0)
    private float legacyconnector$coremodFovStart(float value) {
        return CoremodSitesView1122.FOV_START.listed() ? CoremodSitesView1122.fovStart(value) : value;
    }

    @ModifyReturnValue(method = "getFov", at = @At("RETURN"), require = 0)
    private double legacyconnector$coremodFov(double fov) {
        return (panoramicMode ? CoremodSitesView1122.FOV_DEBUG : CoremodSitesView1122.FOV).listed() ? CoremodSitesView1122.fov(fov, panoramicMode) : fov;
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobHurt(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"), require = 0)
    private void legacyconnector$coremodHurt(GameRenderer self, PoseStack pose, float partialTick, Operation<Void> original) {
        if (CoremodSitesView1122.HURT_OFF.listed() || CoremodSitesView1122.HURT.listed() || CoremodSitesView1122.HURT_DONE.listed()) {
            CoremodSitesView1122.hurt(pose, partialTick, () -> original.call(self, pose, partialTick));
        } else {
            original.call(self, pose, partialTick);
        }
    }

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;bobView(Lcom/mojang/blaze3d/vertex/PoseStack;F)V"), require = 0)
    private void legacyconnector$coremodBob(GameRenderer self, PoseStack pose, float partialTick, Operation<Void> original) {
        if (CoremodSitesView1122.BOB_OFF.listed() || CoremodSitesView1122.BOB.listed()) {
            CoremodSitesView1122.bob(pose, partialTick, () -> original.call(self, pose, partialTick));
        } else {
            original.call(self, pose, partialTick);
        }
    }

    @ModifyExpressionValue(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F", ordinal = 0), require = 0)
    private float legacyconnector$coremodDizzy(float turn, DeltaTracker tracker) {
        return turn > 0.0F && CoremodSitesView1122.DIZZY.listed() && !CoremodSitesView1122.dizzy(tracker.getGameTimeDeltaPartialTick(true)) ? 0.0F : turn;
    }

    /** Whether the HUD is hidden is read once in a frame with a world, right before the HUD. */
    @ModifyExpressionValue(method = "render", at = @At(value = "FIELD", target = "Lnet/minecraft/client/Options;hideGui:Z", opcode = org.objectweb.asm.Opcodes.GETFIELD), require = 0)
    private boolean legacyconnector$coremodBeforeHud(boolean hidden, DeltaTracker tracker, @Local GuiGraphics gui, @Local(ordinal = 0) int mouseX, @Local(ordinal = 1) int mouseY) {
        if (CoremodSitesView1122.BEFORE_HUD.listed()) CoremodSitesView1122.beforeHud(gui, tracker.getGameTimeDeltaPartialTick(true), mouseX, mouseY);
        return hidden;
    }
}
