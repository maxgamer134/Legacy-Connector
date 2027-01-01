package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemFrameRenderer;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.v1_7_10.client.LegacyItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** An item in a frame that a 1.7.10 mod draws itself ({@link LegacyItemRenderer#drawFramed}). */
@Mixin(ItemFrameRenderer.class)
public abstract class FramedItem1710Mixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/entity/decoration/ItemFrame;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderStatic(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;IILcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;I)V"),
            require = 0)
    private void legacyconnector$framedItem1710(ItemRenderer renderer, ItemStack stack, ItemDisplayContext context, int light, int overlay, PoseStack pose,
            MultiBufferSource buffers, Level level, int seed, Operation<Void> original) {
        if (!LegacyItemRenderer.drawFramed(stack, level, pose, buffers, light)) original.call(renderer, stack, context, light, overlay, pose, buffers, level, seed);
    }
}
