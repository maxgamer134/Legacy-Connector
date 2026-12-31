package testmod1710;

import java.util.ArrayList;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;

/** Listings a mod for Minecraft 1.2.5 wrote with Forge's hook, where an item without a listing of its own listed itself. */
public final class AsksItsItem1710 {
    /** Hands the question to its item, whatever that is. */
    public static class Asking extends Block {
        public Item item;

        public Asking() {
            super(Material.rock);
        }

        @Override
        @SuppressWarnings("rawtypes")
        public void addCreativeItems(ArrayList list) {
            item.addCreativeItems(list);
        }
    }

    /** Lists one kind, not its first. */
    public static class OneKind extends Block {
        public Item item;

        public OneKind() {
            super(Material.rock);
        }

        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void addCreativeItems(ArrayList list) {
            list.add(new ItemStack(item, 1, 5));
        }
    }

    /** Adds a kind to what every item listed. */
    public static class AndAnother extends Item {
        @Override
        @SuppressWarnings({"rawtypes", "unchecked"})
        public void addCreativeItems(ArrayList list) {
            super.addCreativeItems(list);
            list.add(new ItemStack(this, 1, 2));
        }
    }

    private AsksItsItem1710() { }
}
