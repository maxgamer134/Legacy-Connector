package org.kylebeep.legacyconnector.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.core.Holder;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A worn piece is drawn, and trimmed, as the material its own {@code getMaterial()} names, as up to 1.20.1 ({@link ArmorCompat#askedHolder}). */
@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerOwnMaterial1201Mixin {
    @WrapOperation(method = "renderArmorPiece(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/entity/EquipmentSlot;ILnet/minecraft/client/model/HumanoidModel;FFFFFF)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ArmorItem;getMaterial()Lnet/minecraft/core/Holder;"), require = 0)
    private Holder<ArmorMaterial> legacyconnector$ownMaterial(ArmorItem item, Operation<Holder<ArmorMaterial>> original) {
        return ArmorCompat.askedHolder(item, original.call(item));
    }
}
