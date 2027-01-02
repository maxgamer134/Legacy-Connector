package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorTexture1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyArmorResource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Forge asked the armor layer for the texture ({@code getArmorResource}, to 1.20.1): a mod's own layer class or its injection there answers for the armor drawn. */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerResource1201Mixin {
    @WrapOperation(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/neoforged/neoforge/client/ClientHooks;getArmorTexture(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ArmorMaterial$Layer;ZLnet/minecraft/world/entity/EquipmentSlot;)Lnet/minecraft/resources/ResourceLocation;"),
            require = 0)
    private ResourceLocation legacyconnector$ownTexture(Entity entity, ItemStack armor, ArmorMaterial.Layer layer, boolean innerModel, EquipmentSlot slot,
            Operation<ResourceLocation> original) {
        boolean overlay = armor.getItem() instanceof ArmorItem item && ArmorCompat.isOverlay(item.getMaterial().value(), layer);
        String suffix = overlay ? "overlay" : null;
        return ArmorTexture1201.ask(this, entity, armor, slot, suffix, () -> {
            ResourceLocation game = original.call(entity, armor, layer, innerModel, slot);
            return (Object) this instanceof LegacyArmorResource own && armor.getItem() instanceof ArmorItem item
                    ? own.legacyconnector$armorLocation(item, innerModel, suffix, game) : game;
        });
    }
}
