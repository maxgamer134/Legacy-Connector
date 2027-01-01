package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPlayer1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122b;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122b.CAPE_CHEST}, {@code CAPE_SHOWN}): 1.12.2 coremods hooked {@code LayerCape.doRenderLayer}: the
 * chest stack it checks for an elytra (a hook answers another stack) and whether the cape is drawn at all. 1.21's {@code CapeLayer.render} makes the same
 * checks. A no-op without such a hook.
 */
@CoremodHook
@Mixin(CapeLayer.class)
public abstract class CapeLayerHookRender1122bMixin {
    private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V";

    /** The cape hook ran where 1.12 had it: only for a visible player that shows a cape. */
    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodCapeShown(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (player == null) return;
        if (CoremodSitesPlayer1122.CAPE_TAKEN.listed() && CoremodSitesRender1122b.capeTaken(player, pose, buffers, light, partialTick)) {
            ci.cancel();
            return;
        }
        if (!CoremodSitesRender1122b.CAPE_SHOWN.listed()) return;
        if (player.isInvisible() || !player.isModelPartShown(PlayerModelPart.CAPE) || player.getSkin().capeTexture() == null) return;
        if (!CoremodSitesRender1122b.capeShown(EntityBridge1122.wrap(player))) ci.cancel();
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/AbstractClientPlayer;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"),
            require = 0)
    private ItemStack legacyconnector$coremodCapeChest(AbstractClientPlayer player, EquipmentSlot slot, Operation<ItemStack> original) {
        ItemStack stack = original.call(player, slot);
        return CoremodSitesRender1122b.CAPE_CHEST.listed() ? CoremodSitesRender1122b.capeChest(stack, EntityBridge1122.wrap(player)) : stack;
    }
}
