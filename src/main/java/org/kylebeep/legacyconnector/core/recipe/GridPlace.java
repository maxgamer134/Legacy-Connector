package org.kylebeep.legacyconnector.core.recipe;

import net.minecraft.world.item.crafting.CraftingInput;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CutGrid1201;

/**
 * The grid a crafting input was cut out of and where in it the input lies, for recipes of old versions, which were asked with the whole grid. Not known for an
 * input made without {@link CraftingInput#ofPositioned}, nor for one of a size no old crafting grid had (a machine of today that hands over its own few slots):
 * those are shown in the upper left of a 3x3, or of a larger grid when they are larger.
 */
public final class GridPlace {
    private GridPlace() {}

    /** Whether the grid is known: the player's 2x2, or 3x3 and more. */
    public static boolean known(CraftingInput input) {
        if (!(input instanceof CutGrid1201 cut)) return false;
        int width = cut.legacyconnector$gridWidth(), height = cut.legacyconnector$gridHeight();
        return width == 2 && height == 2 || width >= 3 && height >= 3;
    }

    public static int width(CraftingInput input) {
        return known(input) ? ((CutGrid1201) input).legacyconnector$gridWidth() : Math.max(3, input.width());
    }

    public static int height(CraftingInput input) {
        return known(input) ? ((CutGrid1201) input).legacyconnector$gridHeight() : Math.max(3, input.height());
    }

    public static int left(CraftingInput input) {
        return known(input) ? ((CutGrid1201) input).legacyconnector$left() : 0;
    }

    public static int top(CraftingInput input) {
        return known(input) ? ((CutGrid1201) input).legacyconnector$top() : 0;
    }

    /** {@code to}, an input of the same size with other items, lies where {@code from} does. */
    public static CraftingInput same(CraftingInput from, CraftingInput to) {
        if (from instanceof CutGrid1201 a && to instanceof CutGrid1201 b && from.width() == to.width() && from.height() == to.height()) {
            b.legacyconnector$cutFrom(a.legacyconnector$gridWidth(), a.legacyconnector$gridHeight(), a.legacyconnector$left(), a.legacyconnector$top());
        }
        return to;
    }
}
