package org.kylebeep.legacyconnector.compat.nei;

import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;

/** What the NEI shim asks of the recipe viewer that stands in for NEI's overlay; set as {@link NeiBridge#viewer} while the viewer is up. Client thread. */
public interface NeiViewer {
    /** The text in the viewer's search field. */
    String searchText();

    /** Searches for the text, as if the player had typed it. */
    void searchText(String text);

    /** Whether the player types in the viewer's search field. */
    boolean searchFocused();

    /** Whether the position (GUI coordinates) is over the viewer's item list. */
    boolean overList(int x, int y);

    /**
     * Opens the categories a transfer area names: those of the given handlers and the game's own one for {@code vanilla} ("crafting", "smelting",
     * "fuel", "brewing" or null). False when there is none with a recipe; then nothing opens. With {@code probe} it only answers.
     */
    boolean open(List<TemplateRecipeHandler> handlers, String vanilla, boolean probe);

    /** Brings the item list up to date with {@link NeiBridge#hiddenItems()}. */
    void refreshHidden();
}
