package org.kylebeep.legacyconnector.v1_18_2.jei7;

import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.resources.ResourceLocation;

/**
 * Added to a translated mod's recipe category of JEI 5 to 9 ({@code forward/1.18.2/mc-bridges.tsv}): the category is known by an id and a recipe class, and
 * lays its slots out from the recipe's ingredients; JEI 19 asks for a {@link RecipeType} and builds slots. A method the category declares itself wins.
 */
public interface Jei7Category extends IRecipeCategory<Object> {
    ResourceLocation getUid();

    Class<?> getRecipeClass();

    default void setIngredients(Object recipe, IIngredients7 ingredients) {
    }

    default void setRecipe(IRecipeLayout7 layout, Object recipe, IIngredients7 ingredients) {
    }

    @Override
    @SuppressWarnings("unchecked")
    default RecipeType<Object> getRecipeType() {
        return (RecipeType<Object>) Jei7.register(getUid(), getRecipeClass());
    }

    @Override
    default void setRecipe(IRecipeLayoutBuilder builder, Object recipe, IFocusGroup focuses) {
        Ingredients7 ingredients = new Ingredients7();
        setIngredients(recipe, ingredients);
        Layout7 layout = new Layout7(this, focuses);
        setRecipe(layout, recipe, ingredients);
        layout.build(builder);
    }

    /** JEI 5 to 7 (1.14 to 1.16): what a category draws over its background, asked with no stack; the mod's own override is the one that runs. */
    default void draw(Object recipe, double mouseX, double mouseY) {
    }

    @Override
    default void draw(Object recipe, mezz.jei.api.gui.ingredient.IRecipeSlotsView slots, net.minecraft.client.gui.GuiGraphics graphics,
            double mouseX, double mouseY) {
        org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192.pose(graphics);
        draw(recipe, mouseX, mouseY);
    }
}
