package legacyconnector.v1_12_2.net.minecraft.enchantment;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;

/** Curse of vanishing. */
public class EnchantmentVanishingCurse extends Enchantment {
    protected EnchantmentVanishingCurse(Enchantment.Rarity rarityIn, EntityEquipmentSlot... slots) {
        super(rarityIn, EnumEnchantmentType.ALL, slots);
        setName("vanishing_curse");
    }

    /** The game's own vanishing_curse: mods tell it from other enchantments by this class. */
    public static EnchantmentVanishingCurse mcc$vanilla() {
        return new EnchantmentVanishingCurse(Enchantment.Rarity.VERY_RARE, EntityEquipmentSlot.values());
    }

    @Override
    public int getMinEnchantability(int level) {
        return 25;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return 50;
    }

    @Override
    public boolean isTreasureEnchantment() {
        return true;
    }

    @Override
    public boolean isCurse() {
        return true;
    }
}
