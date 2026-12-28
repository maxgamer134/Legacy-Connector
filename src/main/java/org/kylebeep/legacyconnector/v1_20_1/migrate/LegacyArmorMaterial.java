package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * Stands in for {@code net.minecraft.world.item.equipment.ArmorMaterial} of 1.20.1, an interface a mod implemented (usually with an enum). In 1.21.1 it is a final record
 * held in a registry; {@link ArmorCompat} builds that record from an implementation of this interface.
 */
public interface LegacyArmorMaterial {
    int getDurabilityForType(ArmorItem.Type type);

    int getDefenseForType(ArmorItem.Type type);

    int getEnchantmentValue();

    SoundEvent getEquipSound();

    Ingredient getRepairIngredient();

    String getName();

    float getToughness();

    /** New in 1.16: a 1.14 or 1.15 material does not have it and resists nothing. */
    default float getKnockbackResistance() {
        return 0.0F;
    }
}
