package legacyconnector.v1_12_2.net.minecraft.enchantment;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;

/** Curse of binding. */
public class EnchantmentBindingCurse extends Enchantment {
    protected EnchantmentBindingCurse(Enchantment.Rarity rarityIn, EntityEquipmentSlot... slots) {
        super(rarityIn, EnumEnchantmentType.WEARABLE, slots);
        setName("binding_curse");
    }

    /** The game's own binding_curse: mods tell it from other enchantments by this class. */
    public static EnchantmentBindingCurse mcc$vanilla() {
        return new EnchantmentBindingCurse(Enchantment.Rarity.VERY_RARE, EntityEquipmentSlot.HEAD, EntityEquipmentSlot.CHEST, EntityEquipmentSlot.LEGS, EntityEquipmentSlot.FEET);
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
