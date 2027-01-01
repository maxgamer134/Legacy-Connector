package org.kylebeep.legacyconnector.v1_12_2.bridge;

import legacyconnector.v1_12_2.net.minecraft.item.crafting.Ingredient;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;

/**
 * What the four recipe classes of 1.12.2 have in common for the layer: the game's shaped and shapeless recipes and Forge's ore recipes list their ingredients.
 * Forge's are no subclasses of the game's (nor were they in any version before), and mods tell them apart by class.
 */
public interface ListedGrid1122 {
    /** Whether the ingredients lie in a pattern, row by row, {@link #mcc$width} wide. */
    boolean mcc$shaped();

    /** The width of the pattern, 0 without one. */
    int mcc$width();

    int mcc$height();

    NonNullList<Ingredient> mcc$items();
}
