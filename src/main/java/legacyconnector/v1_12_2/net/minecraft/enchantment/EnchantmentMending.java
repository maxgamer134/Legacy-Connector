package legacyconnector.v1_12_2.net.minecraft.enchantment;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;

/** Mending. */
public class EnchantmentMending extends Enchantment {
    protected EnchantmentMending(Enchantment.Rarity rarityIn, EntityEquipmentSlot... slots) {
        super(rarityIn, EnumEnchantmentType.BREAKABLE, slots);
        setName("mending");
    }

    /** The game's own mending: mods tell it from other enchantments by this class. */
    public static EnchantmentMending mcc$vanilla() {
        return new EnchantmentMending(Enchantment.Rarity.RARE, EntityEquipmentSlot.values());
    }

    @Override
    public int getMinEnchantability(int level) {
        return level * 25;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return getMinEnchantability(level) + 50;
    }

    @Override
    public boolean isTreasureEnchantment() {
        return true;
    }
}
