package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.item.crafting.Ingredient;

/**
 * Forge 1.19.2/1.20.1 custom ingredients were {@code Ingredient} subclasses ({@code CompoundIngredient}, {@code PartialNBTIngredient}, a mod's own); on
 * 1.21.1 most are a plain {@code Ingredient} carrying an {@code ICustomIngredient}. Code written for Forge told them apart by class
 * ({@code ingredient.getClass() == Ingredient.class} meant "vanilla"), and mixins into Forge's classes added methods to them.
 */
public final class IngredientClasses1201 {
    private IngredientClasses1201() {}

    /**
     * {@code getClass()} of legacy code: a plain {@code Ingredient} carrying a custom ingredient answers the custom part's class (the 1.21.1 class of the
     * Forge subclass it was: {@code CompoundIngredient}, the data-component ingredient of the NBT ones, a native mod's own); everything else its own class.
     * A legacy subclass of the layer's {@code AbstractIngredient} is its own class already.
     */
    public static Class<?> classOf(Object o) {
        Class<?> c = o.getClass();
        if (c == Ingredient.class) {
            Object part = customPart(o);
            if (part != null) return part.getClass();
        }
        return c;
    }

    /** The custom part of a plain {@code Ingredient} that carries one, or null (a vanilla ingredient, a legacy subclass, or no ingredient at all). */
    public static Object customPart(Object o) {
        if (o == null || o.getClass() != Ingredient.class) return null;
        Ingredient i = (Ingredient) o;
        return i.isCustom() ? i.getCustomIngredient() : null;
    }
}
