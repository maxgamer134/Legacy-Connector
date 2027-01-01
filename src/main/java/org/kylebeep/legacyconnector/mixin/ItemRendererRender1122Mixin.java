package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122}): 1.12.2 coremods drew items themselves (RenderItem.renderItem with a holder or a
 * transform, renderItemModelIntoGUI, renderModel) and watched item models being drawn (renderItem(stack, model), renderItemModel). Vanilla's
 * ItemRenderer.render does all of these in one method, so the hooks run at the matching points of it; the legacy RenderItem draws through it too.
 * A no-op without such hooks.
 */
@CoremodHook
@Mixin(ItemRenderer.class)
public abstract class ItemRendererRender1122Mixin {
    private static final String RENDER = "render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V";
    private static final String STATIC = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "Lnet/minecraft/world/level/Level;III)V";

    @Inject(method = STATIC, at = @At("HEAD"), require = 0)
    private void legacyconnector$coremodRender1122StaticStart(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, Level level, int light, int overlay, int seed, CallbackInfo ci) {
        if (CoremodSitesRender1122.ITEM_TAKEN_HELD.listed() || CoremodSitesRender1122.ITEM_TAKEN_PLAIN.listed()
                || CoremodSitesRender1122.ITEM_DISPLAY_MODEL.listed()) {
            CoremodSitesRender1122.staticDrawStart(holder, stack);
        }
    }

    @Inject(method = STATIC, at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodRender1122StaticEnd(LivingEntity holder, ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, Level level, int light, int overlay, int seed, CallbackInfo ci) {
        if (CoremodSitesRender1122.ITEM_TAKEN_HELD.listed() || CoremodSitesRender1122.ITEM_TAKEN_PLAIN.listed()
                || CoremodSitesRender1122.ITEM_DISPLAY_MODEL.listed()) {
            CoremodSitesRender1122.staticDrawEnd();
        }
    }

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRender1122ItemDraw(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose, MultiBufferSource buffers,
            int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (!CoremodSitesRender1122.ITEM_TAKEN_HELD.listed() && !CoremodSitesRender1122.ITEM_TAKEN_PLAIN.listed() && !CoremodSitesRender1122.ITEM_TAKEN_GUI.listed()
                && !CoremodSitesRender1122.ITEM_DISPLAY_MODEL.listed()) return;
        if (CoremodSitesRender1122.itemDraw(stack, context, leftHand, model, pose, buffers, light, overlay)) ci.cancel();
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 0, shift = At.Shift.AFTER),
            cancellable = true, require = 0)
    private void legacyconnector$coremodRender1122ItemModelDraw(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (!CoremodSitesRender1122.ITEM_MODEL_DRAWN.listed() && !CoremodSitesRender1122.ITEM_TAKEN_MODEL.listed()) return;
        if (CoremodSitesRender1122.itemModelDraw(stack, model, pose, buffers, light, overlay)) {
            pose.popPose(); // the method pushed the pose before; its own pop is skipped with the rest
            ci.cancel();
        }
    }

    @Inject(method = RENDER, at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"), require = 0)
    private void legacyconnector$coremodRender1122ItemQuadsDrawn(ItemStack stack, ItemDisplayContext context, boolean leftHand, PoseStack pose,
            MultiBufferSource buffers, int light, int overlay, BakedModel model, CallbackInfo ci) {
        if (CoremodSitesRender1122.ITEM_QUADS_DRAWN.listed()) CoremodSitesRender1122.itemQuadsDrawn(stack, model, pose, buffers, light, overlay);
    }
}
