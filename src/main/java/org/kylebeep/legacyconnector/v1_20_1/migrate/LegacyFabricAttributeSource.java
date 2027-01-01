package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.common.collect.Multimap;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;

/**
 * Implemented (by the loader, a {@code mark:} row of {@code forward/fabric-1.20.1/mc-bridges.tsv}) by a Fabric mod's item class that overrides Fabric API
 * 1.20.1's {@code FabricItem.getAttributeModifiers(ItemStack, EquipmentSlot)}, which 1.21.1's Fabric API does not have
 * ({@link OverrideHooks1201#onItemAttributes} asks it).
 */
public interface LegacyFabricAttributeSource {
    Multimap<Attribute, AttributeModifier> getAttributeModifiers(ItemStack stack, EquipmentSlot slot);
}
