package org.kylebeep.legacyconnector.mixin;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.ClientHooks;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ArmorPieceDrawn;
import org.kylebeep.legacyconnector.v1_20_1.migrate.Round7ClientCompat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Forge 1.20.1's {@code Item.getArmorTexture(stack, entity, slot, type)} (a String path; MCreator armour and many others override it) is not an override of
 * anything in 1.21.1, where the worn armour's texture comes from the material's layers. The armour layer asks {@code ClientHooks.getArmorTexture} per layer;
 * a mod item's surviving 1.20.1 method answers first (type null for the first layer, "overlay" for the others, as Forge passed it).
 */
@Mixin(ClientHooks.class)
public abstract class ClientHooksArmorTextureMixin {
    @Inject(method = "getArmorTexture", at = @At("HEAD"), cancellable = true, require = 0)
    private static void legacyconnector$legacyArmorTexture(Entity entity, ItemStack armor, ArmorMaterial.Layer layer, boolean innerModel, EquipmentSlot slot,
            CallbackInfoReturnable<Identifier> cir) {
        ArmorPieceDrawn.note(armor.getItem(), innerModel);
        String type = null;
        if (armor.getItem() instanceof ArmorItem a && ArmorCompat.isOverlay(a.getMaterial().value(), layer)) type = "overlay";
        String custom = Round7ClientCompat.legacyArmorTexture(armor.getItem(), armor, entity, slot, type);
        if (custom != null) {
            Identifier id = Identifier.tryParse(custom);
            if (id != null) cir.setReturnValue(id);
        }
    }
}
