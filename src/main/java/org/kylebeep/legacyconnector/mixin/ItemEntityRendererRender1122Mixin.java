package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemEntityRenderer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122}): 1.12.2 coremods drew item entities themselves, spaced a flat stack's copies and
 * counted them (RenderEntityItem.doRender, getModelCount). Here the same hooks reach vanilla's item entity renderer; the legacy RenderEntityItem draws
 * through it too. A no-op without such hooks.
 */
@CoremodHook
@Mixin(ItemEntityRenderer.class)
public abstract class ItemEntityRendererRender1122Mixin {
    private static final String RENDER = "render(Lnet/minecraft/world/entity/item/ItemEntity;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    private static final String COPIES = "renderMultipleFromCount(Lnet/minecraft/client/renderer/entity/ItemRenderer;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/ItemStack;Llegacyconnector/v1_21_1/net/minecraft/client/resources/model/BakedModel;Z"
            + "Lnet/minecraft/util/RandomSource;)V";

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRender1122ItemEntity(ItemEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        if (!CoremodSitesRender1122.ITEM_ENTITY_TAKEN.listed() && !CoremodSitesRender1122.ITEM_ENTITY_SPREAD.listed()
                && !CoremodSitesRender1122.ITEM_ENTITY_SPREAD_START.listed()) return;
        if (CoremodSitesRender1122.itemEntityDraw(entity, yaw, partialTick, pose, buffers, light)) {
            CoremodSitesRender1122.itemEntityDrawn();
            ci.cancel();
        }
    }

    @Inject(method = RENDER, at = @At("RETURN"), require = 0)
    private void legacyconnector$coremodRender1122ItemEntityEnd(ItemEntity entity, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        CoremodSitesRender1122.itemEntityDrawn();
    }

    @ModifyExpressionValue(method = COPIES, at = @At(value = "CONSTANT", args = "floatValue=-0.09375"), require = 0)
    private static float legacyconnector$coremodRender1122SpreadStart(float value, @Local(argsOnly = true) ItemStack stack) {
        return CoremodSitesRender1122.ITEM_ENTITY_SPREAD_START.listed() ? CoremodSitesRender1122.itemEntitySpread(value, stack, true) : value;
    }

    @ModifyExpressionValue(method = COPIES, at = @At(value = "CONSTANT", args = "floatValue=0.09375"), require = 0)
    private static float legacyconnector$coremodRender1122Spread(float value, @Local(argsOnly = true) ItemStack stack) {
        return CoremodSitesRender1122.ITEM_ENTITY_SPREAD.listed() ? CoremodSitesRender1122.itemEntitySpread(value, stack, false) : value;
    }

    @WrapOperation(method = COPIES, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;getCount()I", ordinal = 0), require = 0)
    private static int legacyconnector$coremodRender1122Count(ItemStack stack, Operation<Integer> original) {
        int count = original.call(stack);
        return CoremodSitesRender1122.ITEM_ENTITY_COUNT.listed() ? CoremodSitesRender1122.itemEntityCount(stack, count) : count;
    }
}
