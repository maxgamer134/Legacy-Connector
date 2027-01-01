package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.kylebeep.legacyconnector.core.client.OldView;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The last turn of {@code EntityRenderer.setupViewBobbing} up to 1.12.2, for a player old code moves ({@link OldView}): the world's view and the hand's, and only with
 * view bobbing on, as there. Above the default priority for the same reason as {@link GameRendererViewHookMixin}.
 */
@Mixin(value = GameRenderer.class, priority = 1100)
public abstract class GameRendererOldViewMixin {
    @Shadow
    @Final
    Minecraft minecraft;

    @Inject(method = "bobView", at = @At("TAIL"), require = 0)
    private void legacyconnector$oldTilt(PoseStack pose, float partialTick, CallbackInfo ci) {
        if (minecraft.player == null || minecraft.getCameraEntity() != minecraft.player) return;
        float tilt = OldView.tilt(partialTick);
        if (tilt != 0.0F) pose.mulPose(Axis.XP.rotationDegrees(tilt));
    }
}
