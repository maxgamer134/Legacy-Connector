package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemArmor;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.DamageSource;
import legacyconnector.v1_7_10.net.minecraftforge.common.ISpecialArmor;

/** Armour of a 1.7.10 mod that takes a share of a hit itself. */
public final class SpecialArmour1710 {
    private SpecialArmour1710() {}

    public static class Plate extends ItemArmor implements ISpecialArmor {
        private final double share;
        /** How often it was asked, and what it was told to pay. */
        public int asked, paid;

        public Plate(double share, int armorType) {
            super(ArmorMaterial.IRON, 0, armorType);
            this.share = share;
        }

        @Override
        public ArmorProperties getProperties(EntityLivingBase player, ItemStack armor, DamageSource source, double damage, int slot) {
            asked++;
            return new ArmorProperties(0, share, Integer.MAX_VALUE);
        }

        @Override
        public int getArmorDisplay(EntityPlayer player, ItemStack armor, int slot) {
            return 0;
        }

        @Override
        public void damageArmor(EntityLivingBase entity, ItemStack stack, DamageSource source, int damage, int slot) {
            paid += damage;
        }
    }

    public static class Wearer extends EntityPlayer {
        protected Wearer() {
            super(null, null);
        }
    }
}
