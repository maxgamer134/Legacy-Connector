package org.kylebeep.legacyconnector.v1_18_2.jei7;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;

/** {@code IGuiIngredient}. */
public interface IGuiIngredient7<T> {
    T getDisplayedIngredient();

    List<T> getAllIngredients();

    boolean isInput();

    void drawHighlight(PoseStack pose, int color, int xOffset, int yOffset);
}
