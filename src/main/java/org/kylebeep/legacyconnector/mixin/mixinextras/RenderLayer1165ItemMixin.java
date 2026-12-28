package org.kylebeep.legacyconnector.mixin.mixinextras;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.entity.ItemRenderer;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_16_5.client.BlockRender1165;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Render1165;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge 36's {@code MinecraftForgeClient.getRenderLayer()} while an item is drawn: only a layered model ({@code isLayered()}) was drawn layer by
 * layer ({@code ForgeHooksClient.drawItemLayered}), with each layer's render type set; other items drew with none. 1.21.1 draws every item once per
 * render pass and render type: for a layered model the layer is set around each of those draws and put back after.
 */
@Mixin(ItemRenderer.class)
public abstract class RenderLayer1165ItemMixin {
    @WrapOperation(method = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;renderModelLists(Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;"
                    + "Lnet/minecraft/world/item/ItemStack;IILcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;)V"), require = 0)
    private void legacyconnector$layerOfItemPass(ItemRenderer renderer, BakedModel pass, ItemStack stack, int light, int overlay, PoseStack pose,
            VertexConsumer buffer, Operation<Void> original, @Local(argsOnly = true) BakedModel model, @Local RenderType layer) {
        if (!BlockRender1165.isLayered(model)) {
            original.call(renderer, pass, stack, light, overlay, pose, buffer);
            return;
        }
        RenderType before = Render1165.enterRenderLayer(layer);
        try {
            original.call(renderer, pass, stack, light, overlay, pose, buffer);
        } finally {
            Render1165.setRenderLayer(before);
        }
    }
}
