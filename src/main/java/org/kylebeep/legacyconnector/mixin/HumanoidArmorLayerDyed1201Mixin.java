package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorResource;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyDyeableLeatherItem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Worn armour of an old mod that implements {@code DyeableLeatherItem}: up to 1.20.1 the armor layer drew it in the item's own {@code getColor(stack)} and then
 * its "overlay" texture in white. 1.21.1 tints only layers the material calls dyeable, for items in the {@code dyeable} tag, so it was drawn undyed.
 */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerDyed1201Mixin {
    private static final String PIECE = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;"
            + "Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V";

    @Shadow
    private void renderModel(PoseStack pose, MultiBufferSource buffers, int light, Model model, int color, Identifier texture) {
        throw new AssertionError();
    }

    @WrapOperation(method = PIECE, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/extensions/common/IClientItemExtensions;getArmorLayerTintColor(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ArmorMaterial$Layer;II)I"))
    private int legacyconnector$ownColor(IClientItemExtensions extensions, ItemStack stack, LivingEntity entity, ArmorMaterial.Layer layer, int index, int fallback,
            Operation<Integer> original) {
        if (index == 0 && stack.getItem() instanceof LegacyDyeableLeatherItem dyed) return 0xFF000000 | dyed.getColor(stack);
        return original.call(extensions, stack, entity, layer, index, fallback);
    }

    @Shadow
    private boolean usesInnerModel(EquipmentSlot slot) {
        throw new AssertionError();
    }

    /**
     * The overlay right after the one layer of an old material, so before the trim, on the model that layer was drawn on. (An injection behind the loop that
     * captured the stack, the model and the flag as locals was merged but never called, without a word in the log.)
     */
    @WrapOperation(method = PIECE, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/entity/layers/HumanoidArmorLayer;renderModel(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/model/Model;ILnet/minecraft/resources/ResourceLocation;)V"))
    private void legacyconnector$overlay(HumanoidArmorLayer<?, ?, ?> self, PoseStack pose, MultiBufferSource buffers, int light, Model model, int color,
            Identifier texture, Operation<Void> original, @Local(argsOnly = true) LivingEntity entity, @Local(argsOnly = true) EquipmentSlot slot) {
        original.call(self, pose, buffers, light, model, color, texture);
        ItemStack stack = entity.getItemBySlot(slot);
        if (!(stack.getItem() instanceof LegacyDyeableLeatherItem) || !(stack.getItem() instanceof ArmorItem armor)) return;
        ArmorMaterial.Layer overlay = ArmorCompat.overlay(armor.getMaterial().value());
        if (overlay == null) return;
        // a mod's own layer class is asked first, as for the piece itself (HumanoidArmorLayerResource1201Mixin)
        Identifier picture = this instanceof LegacyArmorResource own ? own.getArmorResource(entity, stack, slot, "overlay") : null;
        if (picture == null) picture = ClientHooks.getArmorTexture(entity, stack, overlay, this.usesInnerModel(slot), slot);
        this.renderModel(pose, buffers, light, model, -1, picture);
    }
}
