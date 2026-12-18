package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * 1.20.1's {@code TridentImpalerEnchantment} (impaling) over {@link LegacyEnchantment}: the costs, maximum level and rules of the original, for mods that extend or
 * create it; the effect of the vanilla enchantment itself is the data-driven 1.21.1 one. Generated with the other removed vanilla enchantment classes.
 */
public class LegacyTridentImpalerEnchantment extends LegacyEnchantment {
    public LegacyTridentImpalerEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.TRIDENT, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 1 + (level - 1) * 8;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return getMinCost(level) + 20;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 5;
    }

    /** 1.20.1's impaling bonus: 2.5 damage per level against water mobs. */
    @Override
    public float getDamageBonus(int level, LegacyMobType type) {
        return type == LegacyMobType.WATER ? level * 2.5F : 0.0F;
    }
}
