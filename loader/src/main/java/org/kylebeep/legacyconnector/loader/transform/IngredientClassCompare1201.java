package org.kylebeep.legacyconnector.loader.transform;

import java.util.Set;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;

/**
 * Forge 1.19.2/1.20.1 custom ingredients were {@code Ingredient} subclasses; on 1.21.1 most are a plain {@code Ingredient} carrying an
 * {@code ICustomIngredient}. Legacy code told a vanilla ingredient apart with {@code ingredient.getClass() == Ingredient.class}. Only that test is
 * redirected to {@code IngredientClasses1201.classOf} (a plain Ingredient with a custom part answers the part's class, so the test says "not vanilla"):
 * the {@code getClass()} whose result is compared, by {@code ==}, {@code !=} or {@code equals}, with the constant {@code Ingredient.class}.
 * <p>
 * Every other {@code getClass()} keeps the object's own class, so it agrees with a cast: code that looks a handler up by class and then casts to
 * that class (a class-keyed map of ingredient handlers) gets {@code Ingredient} and casts to {@code Ingredient}. Answering the custom part's class there
 * made the cast fail on the plain Ingredient that carries it.
 */
final class IngredientClassCompare1201 {
    private IngredientClassCompare1201() {}

    static final String INGREDIENT = "net/minecraft/world/item/crafting/Ingredient";
    static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/IngredientClasses1201";

    /** Rewrites the qualifying {@code getClass()} calls of every method of {@code node}; returns how many. */
    static int apply(ClassNode node) {
        return ExactClassTests.apply(node, Set.of(INGREDIENT), HELPER);
    }

    static boolean isGetClass(AbstractInsnNode i) {
        return ExactClassTests.isGetClass(i);
    }
}
