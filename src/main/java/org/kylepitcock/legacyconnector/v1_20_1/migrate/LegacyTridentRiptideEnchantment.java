package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * 1.20.1's {@code TridentRiptideEnchantment} (riptide) over {@link LegacyEnchantment}: the costs, maximum level and rules of the original, for mods that extend or
 * create it; the effect of the vanilla enchantment itself is the data-driven 1.21.1 one. Generated with the other removed vanilla enchantment classes.
 */
public class LegacyTridentRiptideEnchantment extends LegacyEnchantment {
    public LegacyTridentRiptideEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.TRIDENT, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 10 + level * 7;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return 50;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 3;
    }

    @Override
    protected boolean checkCompatibility(LegacyEnchantment other) {
        if (mcc$isView()) return super.checkCompatibility(other);
        return super.checkCompatibility(other) && !LegacyVanillaEnchantments.is(other, "loyalty") && !LegacyVanillaEnchantments.is(other, "channeling");
    }
}
