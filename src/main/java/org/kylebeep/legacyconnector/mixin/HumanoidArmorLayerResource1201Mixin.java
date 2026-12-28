package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge asked the armor layer for the texture ({@code getArmorResource}, to 1.20.1): a mod's own layer class answers for the armor it draws. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerResource1201Mixin {
    @WrapOperation(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/neoforged/neoforge/client/ClientHooks;getArmorTexture(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ArmorMaterial$Layer;ZLnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/resources/Identifier;"),
            require = 0)
    private Identifier legacyconnector$ownTexture(Entity entity, ItemStack armor, ArmorMaterial.Layer layer, boolean innerModel, EquipmentSlot slot,
            Operation<Identifier> original) {
        if (this instanceof LegacyArmorResource own) {
            boolean overlay = armor.getItem() instanceof ArmorItem item && ArmorCompat.isOverlay(item.getMaterial().value(), layer);
            Identifier texture = own.getArmorResource(entity, armor, slot, overlay ? "overlay" : null);
            if (texture != null) return texture;
        }
        return original.call(entity, armor, layer, innerModel, slot);
    }
}
