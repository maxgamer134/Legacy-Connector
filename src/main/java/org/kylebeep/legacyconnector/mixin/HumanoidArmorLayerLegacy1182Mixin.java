package org.kylebeep.legacyconnector.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1.18.2's armor layer drew a piece with {@code renderModel(pose, buffers, light, foil, model, r, g, b, texture)} (E row: put back, drawn through
 * 1.21.1's {@code renderModel} with the colour and {@code renderGlint}), and mods injected at its first call in {@code renderArmorPiece} to draw an
 * extra layer of the piece (Supplementaries' leather armor patterns). 1.21.1 draws the layers in a loop of another overload; {@code lc$legacyArmorPiece}
 * holds the old call (mixin-targets S row moves those injections there) and runs right before 1.21.1's first layer, with the old method's parameters.
 * The old call there is the marker {@code lc$legacyRenderModel} with the same parameters: a mod's own {@code renderModel} (merged over the put-back
 * one, as 1.18.2 mods copied the private method to draw their armor) only gets real arguments.
 * Applied before mods' mixins (priority).
 */
@Mixin(value = HumanoidArmorLayer.class, priority = 100)
public abstract class HumanoidArmorLayerLegacy1182Mixin {
    @Shadow
    private void renderModel(PoseStack pose, MultiBufferSource buffers, int light, Model model, int color, Identifier texture) {
        throw new AssertionError();
    }

    @Shadow
    private void renderGlint(PoseStack pose, MultiBufferSource buffers, int light, Model model) {
        throw new AssertionError();
    }

    /** 1.18.2's {@code renderModel}: the texture tinted with the colour, the enchantment glint over it when {@code foil}. */
    private void renderModel(PoseStack pose, MultiBufferSource buffers, int light, boolean foil, Model model, float r, float g, float b, Identifier texture) {
        if (model == null || texture == null) return;
        this.renderModel(pose, buffers, light, model, ARGB.ARGB32.colorFromFloat(1.0F, r, g, b), texture);
        if (foil) this.renderGlint(pose, buffers, light, model);
    }

    @Inject(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V",
                    ordinal = 0))
    private void lc$legacyArmorPoint(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> model,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch, CallbackInfo ci) {
        lc$legacyArmorPiece(pose, buffers, entity, slot, light, model);
    }

    /** 1.18.2 {@code renderArmorPiece(pose, buffers, entity, slot, light, model)} at its first {@code renderModel} call (draws nothing itself). */
    private void lc$legacyArmorPiece(PoseStack pose, MultiBufferSource buffers, LivingEntity entity, EquipmentSlot slot, int light, HumanoidModel<?> model) {
        this.lc$legacyRenderModel(pose, buffers, light, false, null, 1.0F, 1.0F, 1.0F, null);
    }

    /** The marker of the old first {@code renderModel} call, where mods' injections land; draws nothing. */
    private void lc$legacyRenderModel(PoseStack pose, MultiBufferSource buffers, int light, boolean foil, Model model, float r, float g, float b,
            Identifier texture) {
    }
}
