package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** A recipe of a mod with its own 1.20.1 {@code getRemainingItems(container)} ({@link RecipeCompat#remainders}). */
public interface OldRemainders1201 {
    NonNullList<ItemStack> getRemainingItems(Container container);
}
