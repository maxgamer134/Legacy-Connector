package org.kylebeep.legacyconnector.v1_20_1.migrate;

/**
 * A crafting input that knows the grid it was cut out of (added to {@code CraftingInput} by a mixin). Up to 1.20.1 a recipe was asked with the whole grid and
 * could look at where in it the items lie; 1.21.1 hands over only the part between the first and the last filled row and column.
 */
public interface CutGrid1201 {
    /** Width of the grid, 0 for an input that is a whole grid or was not cut out of one. */
    int legacyconnector$gridWidth();

    int legacyconnector$gridHeight();

    /** The column of the grid the input begins at. */
    int legacyconnector$left();

    /** The row of the grid the input begins at. */
    int legacyconnector$top();

    void legacyconnector$cutFrom(int width, int height, int left, int top);

    /** The container all recipes are shown for this input, null before the first one asked ({@link BridgeHelpers#container}). */
    BridgeHelpers.GridContainer legacyconnector$shown();

    void legacyconnector$shown(BridgeHelpers.GridContainer container);
}
