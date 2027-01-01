package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Coremod hook sites (generic, {@code CoremodSitesRender1122}): 1.12.2 coremods hid the elytra layer and answered the stack it draws an elytra for
 * (LayerElytra.doRenderLayer). Here the same hooks reach vanilla's elytra layer. A no-op without such hooks.
 */
@CoremodHook
@Mixin(ElytraLayer.class)
public abstract class ElytraLayerRender1122Mixin {
    private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";

    @Inject(method = RENDER, at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodRender1122ElytraHidden(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing,
            float limbSwingAmount, float partialTick, float age, float headYaw, float headPitch, CallbackInfo ci) {
        if (CoremodSitesRender1122.ELYTRA_HIDDEN.listed() && CoremodSitesRender1122.elytraHidden(entity)) ci.cancel();
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;getItemBySlot(Lnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/world/item/ItemStack;"),
            require = 0)
    private ItemStack legacyconnector$coremodRender1122ElytraStack(LivingEntity entity, EquipmentSlot slot, Operation<ItemStack> original) {
        ItemStack stack = original.call(entity, slot);
        if (slot != EquipmentSlot.CHEST || !CoremodSitesRender1122.ELYTRA_STACK.listed()) return stack;
        return CoremodSitesRender1122.elytraStack(entity, stack);
    }

    @WrapOperation(method = RENDER, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/RenderType;armorCutoutNoCull(Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/client/renderer/RenderType;"), require = 0)
    private net.minecraft.client.renderer.RenderType legacyconnector$coremodBodies1122Wings(net.minecraft.resources.ResourceLocation picture,
            Operation<net.minecraft.client.renderer.RenderType> original, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) LivingEntity entity) {
        return original.call(CoremodSitesBodies1122.WING_PICTURE.listed() ? CoremodSitesBodies1122.wings(entity, picture) : picture);
    }
}
