package org.kylebeep.legacyconnector.v1_18_2.jei7;

import java.util.function.Function;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import net.minecraft.world.item.ItemStack;

/** {@code ISubtypeInterpreter} of JEI up to 9: a stack's subtype as a string, asked without a context. Mods give it as a lambda. */
public interface SubtypeInterpreter7 extends IIngredientSubtypeInterpreter<ItemStack>, Function<ItemStack, String> {
    String NONE = "";

    @Override
    default String apply(ItemStack stack) {
        return NONE;
    }

    @Override
    default String apply(ItemStack stack, UidContext context) {
        return apply(stack);
    }
}
