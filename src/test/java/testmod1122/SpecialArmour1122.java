package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttribute;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.IAttributeInstance;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.DamageSource;
import legacyconnector.v1_12_2.net.minecraftforge.common.ISpecialArmor;

/** Armour of a 1.12.2 mod that takes a share of a hit itself, and one who wears it. */
public final class SpecialArmour1122 {
    private SpecialArmour1122() {}

    public static class Plate extends ItemArmor implements ISpecialArmor {
        /** What it takes of a hit, and what it was told to pay for that. */
        public double share, armor;
        public int paid;

        public Plate(double share, EntityEquipmentSlot slot) {
            super(ArmorMaterial.IRON, 0, slot);
            this.share = share;
        }

        @Override
        public ArmorProperties getProperties(EntityLivingBase player, ItemStack stack, DamageSource source, double damage, int slot) {
            var properties = new ArmorProperties(0, share, Integer.MAX_VALUE);
            properties.Armor = armor;
            return properties;
        }

        @Override
        public int getArmorDisplay(EntityPlayer player, ItemStack stack, int slot) {
            return 0;
        }

        @Override
        public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {
            paid += damage;
        }
    }

    public static class Wearer extends EntityPlayer {
        public int armor;

        protected Wearer() {
            super(null, null);
        }

        @Override
        public int getTotalArmorValue() {
            return armor;
        }

        @Override
        public IAttributeInstance getEntityAttribute(IAttribute attribute) {
            return null;
        }
    }
}
