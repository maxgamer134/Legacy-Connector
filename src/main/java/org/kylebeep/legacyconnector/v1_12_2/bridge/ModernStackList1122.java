package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.AbstractList;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/**
 * The slots of a modern {@link net.minecraft.world.Container} as the {@code NonNullList<ItemStack>} a 1.12.2 tile entity keeps its
 * items in ({@code chestContents}, {@code furnaceItemStacks}): reads are live views of the modern stacks, writes replace them. Legacy
 * views of the game's block entities use it, so the inventory code of the legacy classes works on the real contents.
 */
public final class ModernStackList1122 extends NonNullList<ItemStack> {
    public ModernStackList1122(net.minecraft.world.Container modern) {
        super(new Slots(modern), ItemStack.EMPTY);
    }

    /**
     * Saved items into a tile entity's list. In 1.12.2 the list was a new one by then: the slots of a view that the data does not name are emptied,
     * or what lay in the block before would stay beside what is loaded. Data without an item list leaves a view as it is.
     */
    public static void load(legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound tag, NonNullList<ItemStack> list) {
        if (list instanceof ModernStackList1122) {
            if (!tag.hasKey("Items", 9)) return;
            for (int i = 0; i < list.size(); i++) if (!list.get(i).isEmpty()) list.set(i, ItemStack.EMPTY);
        }
        legacyconnector.v1_12_2.net.minecraft.inventory.ItemStackHelper.loadAllItems(tag, list);
    }

    private static final class Slots extends AbstractList<ItemStack> {
        private final net.minecraft.world.Container modern;

        Slots(net.minecraft.world.Container modern) {
            this.modern = modern;
        }

        @Override
        public ItemStack get(int index) {
            return Stacks1122.view(modern.getItem(index));
        }

        @Override
        public ItemStack set(int index, ItemStack element) {
            ItemStack before = get(index);
            var put = Stacks1122.toModernLive(element);
            org.kylebeep.legacyconnector.core.BlockEntitiesInGeneration.slot(modern, index, put);
            if (modern instanceof org.kylebeep.legacyconnector.core.FreeBrew.Stand && ModernItems1122.beforeFuel()) {
                org.kylebeep.legacyconnector.core.FreeBrew.fed(modern, index, put);
            }
            modern.setChanged();
            return before;
        }

        @Override
        public int size() {
            return modern.getContainerSize();
        }
    }
}
