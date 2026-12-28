package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** An armor layer class that overrides Forge's {@code getArmorResource(entity, stack, slot, type)} ({@code type} is null or {@code "overlay"}). */
public interface LegacyArmorResource {
    Identifier getArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type);
}
