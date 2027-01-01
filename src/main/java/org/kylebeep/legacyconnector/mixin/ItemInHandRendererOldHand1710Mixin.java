package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.client.FirstPersonPose;
import org.kylebeep.legacyconnector.v1_7_10.client.MapHand1710;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The first person's main hand as 1.7.10 mods knew it: the stack they put into {@code ItemRenderer.itemToRender}, and their maps' own way of being held. */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererOldHand1710Mixin {
    @ModifyVariable(method = "renderArmWithItem", at = @At("HEAD"), argsOnly = true, require = 0)
    private ItemStack legacyconnector$shownStack(ItemStack stack, AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? FirstPersonPose.shown(stack) : stack;
    }

    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0), cancellable = true,
            require = 0)
    private void legacyconnector$oldMap(AbstractClientPlayer player, float partialTicks, float pitch, InteractionHand hand, float swing, ItemStack stack, float lowered,
            PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        if (hand == InteractionHand.MAIN_HAND && MapHand1710.draw(player, stack, pitch, swing, lowered, pose, buffers, light)) ci.cancel();
    }
}
