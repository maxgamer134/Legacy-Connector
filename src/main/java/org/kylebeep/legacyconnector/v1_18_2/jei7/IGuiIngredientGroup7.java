package org.kylebeep.legacyconnector.v1_18_2.jei7;

import java.util.List;
import java.util.Map;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.recipe.IFocus;

/** {@code mezz.jei.api.gui.ingredient.IGuiIngredientGroup} of JEI 5 to 9: the slots of one ingredient type, by index. */
public interface IGuiIngredientGroup7<T> {
    void set(IIngredients7 ingredients);

    void set(int slot, List<T> ingredients);

    void set(int slot, T ingredient);

    void setBackground(int slot, IDrawable background);

    void addTooltipCallback(ITooltipCallback7<T> callback);

    Map<Integer, ? extends IGuiIngredient7<T>> getGuiIngredients();

    void init(int slot, boolean input, int x, int y);

    void init(int slot, boolean input, IIngredientRenderer<T> renderer, int x, int y, int width, int height, int xPadding, int yPadding);

    void setOverrideDisplayFocus(IFocus<T> focus);
}
