package legacyconnector.v1_12_2.mezz.jei.api;

/** JEI 4 (Minecraft 1.12.2) API: recipe lookups (focus creation). Legacy plugins run on the modern JEI through org.kylebeep.legacyconnector.compat.jei.Jei1122Bridge. */
public interface IRecipeRegistry {
    <V> legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<V> createFocus(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus.Mode mode, V ingredient);
    /** The wrappers a category shows. */
    <T extends legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper> java.util.List<T> getRecipeWrappers(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<T> recipeCategory);
    /** Shows one more recipe in a category while the game runs. */
    void addRecipe(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper recipe, String recipeCategoryUid);
    /** Hides a recipe of a category while the game runs. */
    void removeRecipe(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper recipe, String recipeCategoryUid);
    void hideRecipe(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper recipe, String recipeCategoryUid);
    /** JEI 4.13: shows a hidden recipe again. */
    void unhideRecipe(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper recipe, String recipeCategoryUid);
    /** JEI 4 (deprecated there): hides the recipe in every category that has it. */
    void hideRecipe(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper recipe);
    void unhideRecipe(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper recipe);
    /** Hides a whole category (stage and progression mods). */
    void hideRecipeCategory(String recipeCategoryUid);
    void unhideRecipeCategory(String recipeCategoryUid);
    /** The wrappers of a category that take (INPUT) or make (OUTPUT) the focused ingredient. */
    <T extends legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper, V> java.util.List<T> getRecipeWrappers(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<T> recipeCategory, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<V> focus);
    /** JEI 4: the wrapper of a mod's recipe object, found through the handler it registered (null if none takes it). */
    legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper getRecipeWrapper(Object recipe, String recipeCategoryUid);
    /** JEI 3: a recipe object of a mod, found through its handler. */
    void addRecipe(Object recipe);
    void removeRecipe(Object recipe);
    java.util.List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory> getRecipeCategories(java.util.List<String> recipeCategoryUids);
    java.util.List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory> getRecipeCategories();
    /** The categories with a recipe that takes (INPUT) or makes (OUTPUT) the focused ingredient. */
    <V> java.util.List<legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory> getRecipeCategories(legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus<V> focus);
    legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferHandler getRecipeTransferHandler(legacyconnector.v1_12_2.net.minecraft.inventory.Container container, legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory recipeCategory);

    /** The category of a uid, or null. */
    /** A recipe layout a mod draws on its own screen, or null when the category is unknown. */
    default <T extends legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper> legacyconnector.v1_12_2.mezz.jei.api.gui.IRecipeLayoutDrawable createRecipeLayoutDrawable(
            legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory<T> recipeCategory, T recipeWrapper, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus focus) {
        return null;
    }

    default legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory getRecipeCategory(String recipeCategoryUid) {
        for (var c : getRecipeCategories()) if (c != null && c.getUid().equals(recipeCategoryUid)) return c;
        return null;
    }

    /** The machines of a category that the ingredient list shows. */
    java.util.List<Object> getRecipeCatalysts(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory recipeCategory);

    /** JEI 3: the machines that are items. */
    java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getCraftingItems(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory recipeCategory);

    /** The same; the one that is looked up when the focus is one of them. */
    java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> getCraftingItems(legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeCategory recipeCategory, legacyconnector.v1_12_2.mezz.jei.api.recipe.IFocus focus);

    <T> legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeHandler<T> getRecipeHandler(Class<? extends T> recipeClass);

    void addSmeltingRecipe(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> inputs, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output);

    legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper createSmeltingRecipe(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> inputs, legacyconnector.v1_12_2.net.minecraft.item.ItemStack output);

    legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper createAnvilRecipe(legacyconnector.v1_12_2.net.minecraft.item.ItemStack leftInput, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> rightInputs, java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> outputs);

    legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper createBrewingRecipe(java.util.List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> ingredients, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potionInput, legacyconnector.v1_12_2.net.minecraft.item.ItemStack potionOutput);
}
