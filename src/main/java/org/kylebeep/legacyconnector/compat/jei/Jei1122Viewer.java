package org.kylebeep.legacyconnector.compat.jei;

import com.google.common.collect.ImmutableList;
import java.util.List;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory;
import legacyconnector.v1_12_2.mezz.jei.input.ClickedIngredient;
import net.minecraft.client.gui.components.EditBox;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Page;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;

/** What 1.12.2 plugins ask of the recipe viewer that runs, in JEI 4's terms: {@link Jei1122Host#viewer}. Ingredients are the legacy ones. */
public interface Jei1122Viewer {
    // ---------------------------------------------------------------- recipes while the game runs

    void added(Page page, Recipe recipe);

    /** The recipes leave the category, or come back into it. */
    void hidden(Page page, List<Recipe> recipes, boolean hide);

    void categoryHidden(String uid, boolean hide);

    /** A wrapper for one of the viewer's own categories ({@code uid}, or null when only the wrapper's class tells); false when it is none. */
    boolean addVanilla(Object recipe, String uid);

    /** Whether the recipe was one of {@link #addVanilla} or one a plugin registered for such a category; it is gone now. */
    boolean removeVanilla(Object recipe);

    /** One that {@link #removeVanilla} hid is shown again; false for others. */
    boolean showVanilla(Object recipe);

    /**
     * A recipe the viewer has of its own (the game's, a data pack's) leaves its page, or comes back. The plugin's {@code wrapper} is the same object both
     * times; {@code recipe} describes it and is made anew for each call.
     */
    void twinHidden(Object wrapper, VanillaPages.Twin recipe, boolean hide);

    /** The categories with recipes for the ingredient, the viewer's own among them. */
    @SuppressWarnings("rawtypes")
    List<IRecipeCategory> categoriesOf(IFocus<?> focus);

    /** Ingredients join the list, or leave it. */
    <V> void listed(Class<V> cls, List<V> ingredients, boolean add);

    /** Whether the player's list may show the ingredient (no mod and not the player hid it). */
    boolean shows(Object ingredient);

    // ---------------------------------------------------------------- the recipe screen, the list and the bookmarks

    void show(IFocus<?> focus);

    void showCategories(List<String> uids);

    Object recipeUnderMouse();

    Object bookmarkUnderMouse();

    ClickedIngredient<?> bookmarkAt(int mouseX, int mouseY);

    boolean bookmark(Object ingredient);

    boolean listDisplayed();

    Object listUnderMouse();

    ClickedIngredient<?> listAt(int mouseX, int mouseY);

    /** What the search leaves in the list, on all pages. */
    ImmutableList<Object> filtered();

    /** What the shown page holds. */
    ImmutableList<Object> visible();

    String searchText();

    void searchText(String text);

    /** The list's search field, or null when it is not found. */
    EditBox searchField();

    // ---------------------------------------------------------------- switches

    boolean toggle(String getter, boolean otherwise);

    void switchToggle(String method);

    /** A mod id as tooltips show the mod's name, null when they show none. */
    String formattedModName(String modId, String standard);

    /** Starts the viewer again, which asks every plugin again. */
    void restart();
}
