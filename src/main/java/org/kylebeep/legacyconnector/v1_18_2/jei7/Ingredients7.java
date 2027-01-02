package org.kylebeep.legacyconnector.v1_18_2.jei7;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientType;
import net.minecraft.world.item.crafting.Ingredient;

/** The ingredients of one recipe, as the old category filled them in. */
final class Ingredients7 implements IIngredients7 {
    private final Map<IIngredientType<?>, List<List<Object>>> inputs = new HashMap<>();
    private final Map<IIngredientType<?>, List<List<Object>>> outputs = new HashMap<>();

    @Override
    public void setInputIngredients(List<Ingredient> list) {
        List<List<Object>> all = new ArrayList<>();
        for (Ingredient ingredient : list) all.add(new ArrayList<>(Arrays.asList((Object[]) ingredient.getItems())));
        inputs.put(VanillaTypes.ITEM_STACK, all);
    }

    @Override
    public <T> void setInput(IIngredientType<T> type, T input) {
        inputs.put(type, one(input));
    }

    @Override
    public <T> void setInputs(IIngredientType<T> type, List<T> list) {
        inputs.put(type, each(list));
    }

    @Override
    public <T> void setInputLists(IIngredientType<T> type, List<List<T>> list) {
        inputs.put(type, lists(list));
    }

    @Override
    public <T> void setOutput(IIngredientType<T> type, T output) {
        outputs.put(type, one(output));
    }

    @Override
    public <T> void setOutputs(IIngredientType<T> type, List<T> list) {
        outputs.put(type, each(list));
    }

    @Override
    public <T> void setOutputLists(IIngredientType<T> type, List<List<T>> list) {
        outputs.put(type, lists(list));
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> List<List<T>> getInputs(IIngredientType<T> type) {
        return (List<List<T>>) (List<?>) inputs.getOrDefault(type, List.of());
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T> List<List<T>> getOutputs(IIngredientType<T> type) {
        return (List<List<T>>) (List<?>) outputs.getOrDefault(type, List.of());
    }

    private static List<List<Object>> one(Object value) {
        List<List<Object>> all = new ArrayList<>();
        List<Object> single = new ArrayList<>();
        if (value != null) single.add(value);
        all.add(single);
        return all;
    }

    private static List<List<Object>> each(List<?> values) {
        List<List<Object>> all = new ArrayList<>();
        for (Object value : values) all.addAll(one(value));
        return all;
    }

    private static <T> List<List<Object>> lists(List<List<T>> values) {
        List<List<Object>> all = new ArrayList<>();
        for (List<T> value : values) all.add(value == null ? new ArrayList<>() : new ArrayList<>(value));
        return all;
    }
}
