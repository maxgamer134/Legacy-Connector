package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/**
 * 1.20.1's {@code LootBonusEnchantment} (looting / fortune / luck of the sea) over {@link LegacyEnchantment}: the costs, maximum level and rules of the original, for mods that extend or
 * create it; the effect of the vanilla enchantment itself is the data-driven 1.21.1 one. Generated with the other removed vanilla enchantment classes.
 */
public class LegacyLootBonusEnchantment extends LegacyEnchantment {
    public LegacyLootBonusEnchantment(Rarity rarity, LegacyEnchantmentCategory category, EquipmentSlot... slots) {
        super(rarity, category, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 15 + (level - 1) * 9;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return (1 + level * 10) + 50;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 3;
    }

    @Override
    protected boolean checkCompatibility(LegacyEnchantment other) {
        if (mcc$isView()) return super.checkCompatibility(other);
        return super.checkCompatibility(other) && !LegacyVanillaEnchantments.is(other, "silk_touch");
    }
}
