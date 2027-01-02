package legacyconnector.v1_12_2.net.minecraft.enchantment;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;

/** Flame: arrows set what they hit on fire. */
public class EnchantmentArrowFire extends Enchantment {
    protected EnchantmentArrowFire(Enchantment.Rarity rarityIn, EntityEquipmentSlot... slots) {
        super(rarityIn, EnumEnchantmentType.BOW, slots);
        setName("arrowFire");
    }

    /** The game's own flame: mods tell it from other enchantments by this class. */
    public static EnchantmentArrowFire mcc$vanilla() {
        return new EnchantmentArrowFire(Enchantment.Rarity.RARE, EntityEquipmentSlot.MAINHAND);
    }

    @Override
    public int getMinEnchantability(int level) {
        return 20;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return 50;
    }
}
