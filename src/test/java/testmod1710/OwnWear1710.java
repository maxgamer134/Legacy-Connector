package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;

/** Tools of a 1.7.10 mod with a maximum of 100 that keep their damage in their own way, and one that does not. */
public final class OwnWear1710 {
    private OwnWear1710() {}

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

    /** Stores what it is given and never says more than its maximum. */
    public static class Modest extends Tool {
        @Override
        public int getDamage(ItemStack stack) {
            return Math.min(super.getDamage(stack), 100);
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

    /** Always says it is whole, and pays for each point of a use. */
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

    /** Keeps its damage in its tag and wears out like any other. */
    public static class Tagged extends Tool {
        @Override
        public int getDamage(ItemStack stack) {
            NBTTagCompound tag = stack.getTagCompound();
            return tag == null ? 0 : tag.getInteger("wear");
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            if (stack.getTagCompound() == null) stack.setTagCompound(new NBTTagCompound());
            stack.getTagCompound().setInteger("wear", damage);
        }
    }

    /** Becomes another item when it is worn down. */
    public static class Turning extends Tool {
        private final Item worn;

        public Turning(Item worn) {
            this.worn = worn;
        }

        @Override
        public void setDamage(ItemStack stack, int damage) {
            super.setDamage(stack, damage);
            if (damage > 100) {
                stack.setItem(worn);
                super.setDamage(stack, 0);
            }
        }
    }

    /** The maximum is known to the stack alone. */
    public static class PerStack extends Item {
        public PerStack() {
            setMaxStackSize(1);
        }

        @Override
        public int getMaxDamage(ItemStack stack) {
            return 100;
        }
    }

    /** The same with subtypes. */
    public static class PerStackKinds extends PerStack {
        public PerStackKinds() {
            setHasSubtypes(true);
        }
    }

    /** Subtypes in the stack's number, and the wear in the tag. */
    public static class TaggedKinds extends Tagged {
        public TaggedKinds() {
            setHasSubtypes(true);
        }
    }

    /** Subtypes without a maximum. */
    public static class Kinds extends Item {
        public Kinds() {
            setHasSubtypes(true);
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
