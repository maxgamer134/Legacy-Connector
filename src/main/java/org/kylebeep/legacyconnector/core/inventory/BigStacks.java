package org.kylebeep.legacyconnector.core.inventory;

import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class BigStacks {
    private BigStacks() {}

    /** Two stacks of this size still add up within an int. */
    public static final int MOST = 1_000_000_000;

    /** What an old item may stack to. */
    public static int ofItem(int asked) {
        return Math.max(1, Math.min(MOST, asked));
    }

    /** A single legacy item that split into a known pair of modern items. */
    public static void followPair(Item first, Item second, int asked) {
        int size = ofItem(asked);
        follow(first, size);
        follow(second, size);
    }

    private static void follow(Item item, int size) {
        if (item == null || item == Items.AIR || item == Items.BARRIER) return; // the barrier stands for a metadata without an item
        var have = item.components();
        if (have.getOrDefault(DataComponents.MAX_STACK_SIZE, 1) == size || size > 1 && have.has(DataComponents.MAX_DAMAGE)) return;
        item.components = DataComponentMap.builder().addAll(have).set(DataComponents.MAX_STACK_SIZE, size).build();
    }
}
