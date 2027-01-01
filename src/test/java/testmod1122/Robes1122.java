package testmod1122;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.item.ItemArmor;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;

/** Leather armour of a 1.12.2 mod that keeps its colour itself, in a class that is not public, as many are. */
public final class Robes1122 {
    public static final List<String> ASKED = new ArrayList<>();

    private Robes1122() {}

    public static ItemArmor robe() {
        return new Robe();
    }

    static class Robe extends ItemArmor {
        Robe() {
            super(ArmorMaterial.LEATHER, 0, EntityEquipmentSlot.CHEST);
        }

        @Override
        public boolean hasOverlay(ItemStack stack) {
            ASKED.add("hasOverlay");
            return true;
        }

        @Override
        public boolean hasColor(ItemStack stack) {
            return stack.hasTagCompound() && stack.getTagCompound().hasKey("robe");
        }

        @Override
        public int getColor(ItemStack stack) {
            ASKED.add("getColor");
            return hasColor(stack) ? stack.getTagCompound().getInteger("robe") : 0x204060;
        }

        @Override
        public void setColor(ItemStack stack, int color) {
            ASKED.add("setColor");
            if (!stack.hasTagCompound()) stack.setTagCompound(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound());
            stack.getTagCompound().setInteger("robe", color);
        }
    }
}
