package org.kylebeep.legacyconnector.mixin;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.client.SwordBlock1710;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The arm of a player who blocks with a 1.7.10 item, as {@link SwordBlock1710#poseArm} has it: the game's own turns inward and after the head. */
@Mixin(HumanoidModel.class)
public abstract class SwordBlockArmMixin1710 {
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow public HumanoidModel.ArmPose rightArmPose;
    @Shadow public HumanoidModel.ArmPose leftArmPose;

    @Inject(method = "poseRightArm", require = 0, cancellable = true, at = @At("HEAD"))
    private void legacyconnector$blockRight(LivingEntity entity, CallbackInfo ci) {
        if (rightArmPose == HumanoidModel.ArmPose.BLOCK && legacyconnector$swordBlock(entity, HumanoidArm.RIGHT, rightArm)) ci.cancel();
    }

    @Inject(method = "poseLeftArm", require = 0, cancellable = true, at = @At("HEAD"))
    private void legacyconnector$blockLeft(LivingEntity entity, CallbackInfo ci) {
        if (leftArmPose == HumanoidModel.ArmPose.BLOCK && legacyconnector$swordBlock(entity, HumanoidArm.LEFT, leftArm)) ci.cancel();
    }

    private static boolean legacyconnector$swordBlock(LivingEntity entity, HumanoidArm side, ModelPart arm) {
        if (!(entity instanceof Player player)) return false;
        ItemStack held = side == player.getMainArm() ? player.getMainHandItem() : player.getOffhandItem();
        if (!SwordBlock1710.blocking(player, side, held)) return false;
        SwordBlock1710.poseArm(arm);
        return true;
    }
}
