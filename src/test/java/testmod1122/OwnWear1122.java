package testmod1122;

import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBlock;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/** Tools of a 1.12.2 mod with a maximum of 100 that keep their damage in their own way, and one that does not. */
public final class OwnWear1122 {
    private OwnWear1122() {}

    public static class Tool extends Item {
        public Tool() {
            setMaxStackSize(1);
            setMaxDamage(100);
        }
    }

    /** Stops at its maximum: worn down, but never gone. */
    public static class Stopping extends Tool {
        @Override
        public void setDamage(ItemStack stack, int damage) {
            super.setDamage(stack, Math.min(damage, 100));
        }
    }

    /** Pays with energy and shows how much is missing: the maximum when it is empty. */
    public static class Powered extends Tool {
        public int energy, asked;

        @Override
        public int getDamage(ItemStack stack) {
            return 100 - energy;
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            asked++;
            energy = Math.max(0, 100 - damage);
        }
    }

    /** Keeps its damage in its tag and wears out like any other. */
    public static class Tagged extends Tool {
        @Override
        public int getDamage(ItemStack stack) {
            return stack.getTagCompound() == null ? 0 : stack.getTagCompound().getInteger("wear");
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            if (stack.getTagCompound() == null) stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound().setInteger("wear", damage);
        }
    }

    /** The maximum is known to the stack alone. */
    public static class PerStack extends Item {
        public PerStack() {
            setMaxStackSize(1);
        }

        @Override
        public boolean isDamageable() {
            return true;
        }

        @Override
        public int getMaxDamage(ItemStack stack) {
            return 100;
        }
    }

    /** The same, with the maximum in the stack's tag: none without it. */
    public static class MaximumInTag extends PerStack {
        @Override
        public int getMaxDamage(ItemStack stack) {
            return stack.getTagCompound() == null ? 0 : stack.getTagCompound().getInteger("Max");
        }
    }

    /** The same, and it stops at that maximum. */
    public static class PerStackStopping extends PerStack {
        @Override
        public void setDamage(ItemStack stack, int damage) {
            super.setDamage(stack, Math.min(damage, 100));
        }
    }

    /** The same, wearing out by its own setDamage. */
    public static class PerStackWearing extends PerStack {
        @Override
        public void setDamage(ItemStack stack, int damage) {
            super.setDamage(stack, damage);
        }
    }

    /** Whole at any time: it pays for every point of damage with energy. */
    public static class Paying extends Tool {
        public long paid;

        @Override
        public int getDamage(ItemStack stack) {
            return 0;
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            paid += damage;
        }
    }

    /** The same as armour. */
    public static class PayingArmor extends legacyconnector.v1_12_2.net.minecraft.item.ItemArmor {
        public long paid;

        public PayingArmor() {
            super(ArmorMaterial.IRON, 0, legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot.CHEST);
        }

        @Override
        public int getDamage(ItemStack stack) {
            return 0;
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            paid += damage;
        }
    }

    /** A block whose stacks alone know their maximum. */
    public static class PerStackBlock extends ItemBlock {
        public PerStackBlock(Block block) {
            super(block);
            setMaxStackSize(1);
        }

        @Override
        public boolean isDamageable() {
            return true;
        }

        @Override
        public int getMaxDamage(ItemStack stack) {
            return 100;
        }
    }

    public static class StoppingBlock extends ItemBlock {
        public StoppingBlock(Block block) {
            super(block);
            setMaxStackSize(1);
            setMaxDamage(100);
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            super.setDamage(stack, Math.min(damage, 100));
        }
    }
}
