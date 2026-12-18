package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/** 1.20.1's {@code ArrowPiercingEnchantment} (piercing) over {@link LegacyEnchantment}: the costs and level of the original. */
public class LegacyArrowPiercingEnchantment extends LegacyEnchantment {
    public LegacyArrowPiercingEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.CROSSBOW, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 1 + (level - 1) * 10;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return 50;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 4;
    }

    /** 1.20.1: piercing excludes multishot. */
    @Override
    protected boolean checkCompatibility(LegacyEnchantment other) {
        if (mcc$isView()) return super.checkCompatibility(other);
        return !(other instanceof LegacyMultiShotEnchantment) && super.checkCompatibility(other);
    }
}
