package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 1.7.10 let an item's {@code IItemRenderer} decide how its dropped item turns and bobs; the game's item entity renderer does both always. */
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererDrop1710Mixin {
    @Inject(method = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$legacyDroppedItem(ItemEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        if (!legacyconnector.v1_7_10.net.minecraftforge.client.MinecraftForgeClient.mcc$anyRenderer()) return;
        if (EntityBridge.wrap(entity) instanceof legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem item
                && LegacyItemRenderer.drawDropped(item, partialTick, pose, buffers, light)) {
            ci.cancel();
        }
    }
}
