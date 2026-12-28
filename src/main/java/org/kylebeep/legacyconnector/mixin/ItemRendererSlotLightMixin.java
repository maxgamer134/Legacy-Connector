package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_7_10.client.SlotLight;
import org.spongepowered.asm.mixin.Mixin;

/** Legacy items in slots are lit as their own game lit them ({@link SlotLight}); other items are drawn unchanged. */
@Mixin(ItemRenderer.class)
public abstract class ItemRendererSlotLightMixin {
    @WrapMethod(method = "render", require = 0)
    private void legacyconnector$slotLight(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay, BakedModel model, Operation<Void> original) {
        if (stack.isEmpty() || !RenderSystem.isOnRenderThread()) {
            original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
            return;
        }
        SlotLight.Scope before = context == ItemDisplayContext.GUI ? SlotLight.enter(stack, model) : SlotLight.enterNested(model);
        try {
            original.call(stack, context, leftHand, pose, buffers, light, overlay, model);
        } finally {
            SlotLight.exit(before);
        }
    }

    @WrapMethod(method = "renderModelLists", require = 0)
    private void legacyconnector$slotLightQuads(BakedModel model, ItemStack stack, int light, int overlay, PoseStack pose, VertexConsumer buffer,
            Operation<Void> original) {
        original.call(model, stack, light, overlay, pose, SlotLight.quads(buffer));
    }
}
