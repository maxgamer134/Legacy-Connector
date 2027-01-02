package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/** An armor layer with Forge's {@code getArmorResource(entity, stack, slot, type)} ({@code type} is null or {@code "overlay"}); see {@link ArmorTexture1201}. */
public interface LegacyArmorResource {
    ResourceLocation getArmorResource(Entity entity, ItemStack stack, EquipmentSlot slot, String type);

    /** The game's own {@code getArmorLocation(item, innerModel, overlay)} up to 1.20.1, put back too: answers {@code game} unless a mod's hook there says else. */
    default ResourceLocation legacyconnector$armorLocation(ArmorItem item, boolean innerModel, String overlay, ResourceLocation game) {
        return game;
    }
}
