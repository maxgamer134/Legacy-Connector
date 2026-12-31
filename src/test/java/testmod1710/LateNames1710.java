package testmod1710;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemBlock;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** A mod's block of many machines, whose item learns the name of each kind after the block is registered and lists the named kinds only. */
public final class LateNames1710 {
    public static class Machines extends Block {
        public Machines(String name) {
            super(Material.rock);
            setBlockName(name);
        }
    }

    public static class MachineItem extends ItemBlock {
        public final TreeMap<Integer, String> names = new TreeMap<>();

        public MachineItem(Block block) {
            super(block);
            setMaxDamage(0);
            setHasSubtypes(true);
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return names.get(stack.getItemDamage());
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void getSubItems(Item item, CreativeTabs tab, List list) {
            for (int meta : names.keySet()) list.add(new ItemStack(this, 1, meta));
        }
    }

    /** The same with the hook of Minecraft 1.2.5's Forge, where the item listed itself and its class added the other kinds. */
    public static class MachineItem125 extends ItemBlock {
        public final TreeMap<Integer, String> names = new TreeMap<>();

        public MachineItem125(Block block) {
            super(block);
            setMaxDamage(0);
            setHasSubtypes(true);
        }

        @Override
        public String getUnlocalizedName(ItemStack stack) {
            return names.get(stack.getItemDamage());
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void addCreativeItems(ArrayList list) {
            super.addCreativeItems(list);
            for (int meta : names.keySet()) list.add(new ItemStack(this, 1, meta));
        }
    }

    private LateNames1710() { }
}
