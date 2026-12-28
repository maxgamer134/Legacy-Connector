package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** A GeckoLib 4.8 {@code ItemArmorGeoLayer} that picks the texture of a vanilla armor piece itself. */
public interface GeckoArmorTexture {
    Identifier getVanillaArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type);
}
