package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.entity.EquipmentSlot;

/** 1.20.1's {@code DigDurabilityEnchantment} (unbreaking) over {@link LegacyEnchantment}: the costs and level of the original; the saving of durability itself is the data-driven vanilla enchantment's. */
public class LegacyDigDurabilityEnchantment extends LegacyEnchantment {
    public LegacyDigDurabilityEnchantment(Rarity rarity, EquipmentSlot... slots) {
        super(rarity, LegacyEnchantmentCategory.BREAKABLE, slots);
    }

    @Override
    public int getMinCost(int level) {
        if (mcc$isView()) return super.getMinCost(level);
        return 5 + (level - 1) * 8;
    }

    @Override
    public int getMaxCost(int level) {
        if (mcc$isView()) return super.getMaxCost(level);
        return super.getMinCost(level) + 50;
    }

    @Override
    public int getMaxLevel() {
        if (mcc$isView()) return super.getMaxLevel();
        return 3;
    }

    /**
     * {@code DigDurabilityEnchantment.shouldIgnoreDurabilityDrop(stack, level, random)} of 1.20.1: armor keeps its durability 40% of the time, other
     * items with chance {@code level / (level + 1)} (mods with their own durability use call it to honour unbreaking).
     */
    public static boolean shouldIgnoreDurabilityDrop(net.minecraft.world.item.ItemStack stack, int level, net.minecraft.util.RandomSource random) {
        if (stack.getItem() instanceof net.minecraft.world.item.ArmorItem && random.nextFloat() < 0.6F) return false;
        return random.nextInt(level + 1) > 0;
    }
}
