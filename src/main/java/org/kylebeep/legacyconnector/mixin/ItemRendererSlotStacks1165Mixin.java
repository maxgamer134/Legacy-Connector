package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.client.SlotStacks1165;
import org.spongepowered.asm.mixin.Mixin;

/** An old item renderer that draws a slot's icon with a pose stack of its own draws it in the slot ({@link SlotStacks1165}); other items are drawn unchanged. */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererSlotStacks1165Mixin {
    @WrapMethod(method = "render", require = 0)
    private void legacyconnector$slotStacks(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay, BakedModel model, Operation<Void> original) {
        if (SlotStacks1165.concerns(stack, context, model)) {
            SlotStacks1165.draw(pose, buffers, p -> original.call(stack, context, leftHand, p, buffers, light, overlay, model));
        } else {
            original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
        }
    }
}
