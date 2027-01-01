package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.kylebeep.legacyconnector.v1_12_2.bridge.CoremodSites1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.kylebeep.legacyconnector.mixinplugin.CoremodHook;

/**
 * Coremod hook site (generic, {@code CoremodSites1122.ARMOR_HIDDEN}): 1.12.2 coremods put a hook in {@code LayerArmorBase.renderArmorLayer} that answers
 * true for an armour piece that is not to be drawn. A no-op without such a hook.
 */
@CoremodHook
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerHiddenHookMixin {
    private static final String PIECE = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V";

    @Inject(method = PIECE, at = @At("HEAD"), cancellable = true, require = 0)
    private void legacyconnector$coremodArmorHidden(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> model,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        if (CoremodSites1122.ARMOR_HIDDEN.listed() && CoremodSites1122.armorHidden(entity, entity.getItemBySlot(slot))
                || CoremodSitesBodies1122.ARMOR_LEFT.listed() && CoremodSitesBodies1122.armorLeft(entity, slot, limbSwing, limbSwingAmount, partialTick, ageInTicks, netHeadYaw, headPitch)) ci.cancel();
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = PIECE, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;getArmorTexture(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;"
                    + "Lnet/minecraft/world/item/ArmorMaterial$Layer;ZLnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/resources/ResourceLocation;"), require = 0)
    private net.minecraft.resources.ResourceLocation legacyconnector$coremodBodies1122Armor(net.minecraft.world.entity.Entity entity,
            net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.ArmorMaterial.Layer layer, boolean inner, EquipmentSlot slot,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<net.minecraft.resources.ResourceLocation> original) {
        var own = original.call(entity, stack, layer, inner, slot);
        return CoremodSitesBodies1122.ARMOR_PICTURE.listed() ? CoremodSitesBodies1122.armor(entity, stack, slot, own) : own;
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = PIECE, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderGlint(Lcom/mojang/blaze3d/vertex/PoseStack;"
                    + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;)V"), require = 0)
    private void legacyconnector$coremodPictures1122Glint(HumanoidArmorLayer<?, ?, ?> layer, com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers, int light, net.minecraft.client.model.Model model,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) LivingEntity entity) {
        if (CoremodSitesPictures1122.GLINT_RED.listed() || CoremodSitesPictures1122.GLINT_GREEN.listed() || CoremodSitesPictures1122.GLINT_BLUE.listed()) {
            var tinted = CoremodSitesPictures1122.glint(entity, buffers);
            if (tinted != null) {
                model.renderToBuffer(pose, tinted, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
                return;
            }
        }
        original.call(layer, pose, buffers, light, model);
    }
}
