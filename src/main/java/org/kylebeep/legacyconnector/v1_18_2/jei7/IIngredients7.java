package org.kylebeep.legacyconnector.v1_18_2.jei7;

import java.util.List;
import mezz.jei.api.ingredients.IIngredientType;
import net.minecraft.world.item.crafting.Ingredient;

/** {@code mezz.jei.api.ingredients.IIngredients} of JEI 5 to 9: what a category's {@code setIngredients} names for a recipe. */
public interface IIngredients7 {
    void setInputIngredients(List<Ingredient> inputs);

    <T> void setInput(IIngredientType<T> type, T input);

    <T> void setInputs(IIngredientType<T> type, List<T> inputs);

    <T> void setInputLists(IIngredientType<T> type, List<List<T>> inputs);

    <T> void setOutput(IIngredientType<T> type, T output);

    <T> void setOutputs(IIngredientType<T> type, List<T> outputs);

    <T> void setOutputLists(IIngredientType<T> type, List<List<T>> outputs);

    <T> List<List<T>> getInputs(IIngredientType<T> type);

    <T> List<List<T>> getOutputs(IIngredientType<T> type);
}
