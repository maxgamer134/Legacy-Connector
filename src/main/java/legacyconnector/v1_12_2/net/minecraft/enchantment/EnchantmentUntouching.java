package legacyconnector.v1_12_2.net.minecraft.enchantment;

import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** Silk touch. */
public class EnchantmentUntouching extends Enchantment {
    protected EnchantmentUntouching(Enchantment.Rarity rarityIn, EntityEquipmentSlot... slots) {
        super(rarityIn, EnumEnchantmentType.DIGGER, slots);
        setName("untouching");
    }

    /** The game's own silk_touch: mods tell it from other enchantments by this class. */
    public static EnchantmentUntouching mcc$vanilla() {
        return new EnchantmentUntouching(Enchantment.Rarity.VERY_RARE, EntityEquipmentSlot.MAINHAND);
    }

    @Override
    public int getMinEnchantability(int level) {
        return 15;
    }

    @Override
    public int getMaxEnchantability(int level) {
        return super.getMinEnchantability(level) + 50;
    }

    @Override
    protected boolean canApplyTogether(Enchantment other) {
        return super.canApplyTogether(other) && other != legacyconnector.v1_12_2.net.minecraft.init.Enchantments.FORTUNE;
    }

    @Override
    public boolean canApply(ItemStack stack) {
        return stack.getItem() == legacyconnector.v1_12_2.net.minecraft.init.Items.SHEARS || super.canApply(stack);
    }
}
