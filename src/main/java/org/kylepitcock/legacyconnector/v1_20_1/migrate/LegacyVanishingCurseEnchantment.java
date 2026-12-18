package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * 1.20.1's {@code VanishingCurseEnchantment} (curse of vanishing) over {@link LegacyEnchantment}: the costs, maximum level and rules of the original, for mods that extend or
 * create it; the effect of the vanilla enchantment itself is the data-driven 1.21.1 one. Generated with the other removed vanilla enchantment classes.
 */
public class LegacyVanishingCurseEnchantment extends LegacyEnchantment {
    public LegacyVanishingCurseEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.VANISHABLE, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 25;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return 50;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 1;
    }

    @Override
    public boolean isTreasureOnly() {
        if (mcc$isView()) return super.isTreasureOnly();
        return true;
    }

    @Override
    public boolean isCurse() {
        if (mcc$isView()) return super.isCurse();
        return true;
    }
}
