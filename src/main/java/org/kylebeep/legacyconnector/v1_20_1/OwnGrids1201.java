package org.kylebeep.legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Crafting grids of mods for 1.13.2 to 1.20.1 that keep their stacks elsewhere: a class below the game's grid that answers {@code getItem(slot)} from a
 * block entity, a network or an item handler and leaves the grid's own list empty. Up to 1.20.1 every recipe asked the grid slot by slot
 * ({@code getItem(column + row * width)}); 1.21.1 builds the recipe's input from {@code getItems()}, which reads that empty list, so such a grid never
 * had a result. For those classes the list is what the slots answer.
 */
public final class OwnGrids1201 {
    private OwnGrids1201() {}

    private static final ClassValue<Boolean> BY_SLOT = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return type != TransientCraftingContainer.class && !LegacyCallers.writtenFor(type).isEmpty();
        }
    };

    /** Whether the grid is a translated mod's own class. */
    public static boolean askedBySlot(CraftingContainer grid) {
        return BY_SLOT.get(grid.getClass());
    }

    /** The grid's stacks, row by row, as its slots answer them. */
    public static List<ItemStack> items(CraftingContainer grid) {
        int size = grid.getWidth() * grid.getHeight();
        List<ItemStack> out = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            ItemStack stack = grid.getItem(i);
            out.add(stack == null ? ItemStack.EMPTY : stack);
        }
        return out;
    }
}
