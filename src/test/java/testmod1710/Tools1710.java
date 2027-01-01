package testmod1710;

import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemAxe;
import legacyconnector.v1_7_10.net.minecraft.item.ItemPickaxe;
import legacyconnector.v1_7_10.net.minecraft.item.ItemSpade;

/** A mod's tools that add nothing to the game's kinds, and a block of any material that names no tool. */
public final class Tools1710 {
    private Tools1710() {}

    public static class Pickaxe extends ItemPickaxe {
        public Pickaxe(Item.ToolMaterial material) {
            super(material);
        }
    }

    public static class Axe extends ItemAxe {
        public Axe(Item.ToolMaterial material) {
            super(material);
        }
    }

    public static class Spade extends ItemSpade {
        public Spade(Item.ToolMaterial material) {
            super(material);
        }
    }

    public static class Lump extends Block {
        public Lump(Material material) {
            super(material);
        }
    }

    /** Stays in the grid and wears by one; up to 3. */
    public static class File extends Item {
        public File() {
            setMaxDamage(3);
            setMaxStackSize(1);
        }

        @Override
        public boolean hasContainerItem(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            return true;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.item.ItemStack getContainerItem(legacyconnector.v1_7_10.net.minecraft.item.ItemStack stack) {
            var worn = stack.copy();
            worn.setItemDamage(stack.getItemDamage() + 1);
            return worn;
        }
    }
}
