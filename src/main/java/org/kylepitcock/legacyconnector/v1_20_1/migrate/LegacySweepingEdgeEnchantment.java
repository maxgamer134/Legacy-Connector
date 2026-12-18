package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * 1.20.1's {@code SweepingEdgeEnchantment} (sweeping edge) over {@link LegacyEnchantment}: the costs, maximum level and rules of the original, for mods that extend or
 * create it; the effect of the vanilla enchantment itself is the data-driven 1.21.1 one. Generated with the other removed vanilla enchantment classes.
 */
public class LegacySweepingEdgeEnchantment extends LegacyEnchantment {
    public LegacySweepingEdgeEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.WEAPON, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 5 + (level - 1) * 9;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return getMinCost(level) + 15;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 3;
    }

    /** {@code SweepingEdgeEnchantment.getSweepingDamageRatio(level)} of 1.20.1: the share of the attack damage a sweep deals. */
    public static float getSweepingDamageRatio(int level) {
        return 1.0F - 1.0F / (float) (level + 1);
    }
}
