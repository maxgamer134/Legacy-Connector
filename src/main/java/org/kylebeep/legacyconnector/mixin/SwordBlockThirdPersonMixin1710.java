package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.client.HookStick1710;
import org.kylebeep.legacyconnector.v1_7_10.client.SwordBlock1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.7.10's RenderPlayer turned a blocking player's sword (an {@code isFull3D} item) across the body; mobs' items it left alone. */
@Mixin(ItemInHandLayer.class)
public abstract class SwordBlockThirdPersonMixin1710 {
    /** ... and put a stick in the hand of one whose fishing hook is out. */
    @ModifyVariable(method = "renderArmWithItem", require = 0, at = @At("HEAD"), argsOnly = true)
    private ItemStack legacyconnector$hookStick(ItemStack stack, LivingEntity entity, ItemStack same, ItemDisplayContext context, HumanoidArm arm) {
        return arm == entity.getMainArm() ? HookStick1710.held(entity, stack) : stack;
    }

    @Inject(method = "renderArmWithItem", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/model/ArmedModel;translateToHand(Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;)V"))
    private void legacyconnector$swordBlock(LivingEntity entity, ItemStack stack, ItemDisplayContext context, HumanoidArm arm, PoseStack pose,
            MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (!(entity instanceof Player player) || !SwordBlock1710.blocking(player, arm, stack)) return;
        var view = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
        if (SwordBlock1710.turns(view)) SwordBlock1710.thirdPerson(pose, arm == HumanoidArm.LEFT ? -1 : 1, view.getItem().shouldRotateAroundWhenRendering());
    }
}
