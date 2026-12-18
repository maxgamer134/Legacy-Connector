package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * 1.20.1's {@code SwiftSneakEnchantment} (swift sneak) over {@link LegacyEnchantment}: the costs, maximum level and rules of the original, for mods that extend or
 * create it; the effect of the vanilla enchantment itself is the data-driven 1.21.1 one. Generated with the other removed vanilla enchantment classes.
 */
public class LegacySwiftSneakEnchantment extends LegacyEnchantment {
    public LegacySwiftSneakEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.ARMOR_LEGS, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return level * 25;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return getMinCost(level) + 50;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 3;
    }

    @Override
    public boolean isTreasureOnly() {
        if (mcc$isView()) return super.isTreasureOnly();
        return true;
    }

    @Override
    public boolean isTradeable() {
        if (mcc$isView()) return super.isTradeable();
        return false;
    }

    @Override
    public boolean isDiscoverable() {
        if (mcc$isView()) return super.isDiscoverable();
        return false;
    }
}
