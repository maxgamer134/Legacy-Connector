package org.kylebeep.legacyconnector.v1_18_2.jei7;

import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.category.IRecipeCategory;

/** {@code mezz.jei.api.gui.IRecipeLayout} of JEI 5 to 9: the slots a category's {@code setRecipe} lays out. */
public interface IRecipeLayout7 {
    IGuiItemStackGroup7 getItemStacks();

    IGuiFluidStackGroup7 getFluidStacks();

    <T> IGuiIngredientGroup7<T> getIngredientsGroup(IIngredientType<T> type);

    IFocus<?> getFocus();

    <V> IFocus<V> getFocus(IIngredientType<V> type);

    IRecipeCategory<?> getRecipeCategory();

    void moveRecipeTransferButton(int x, int y);

    void setShapeless();
}
