package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.item.crafting.Ingredient;

/**
 * Forge 1.19.2/1.20.1 custom ingredients were {@code Ingredient} subclasses ({@code CompoundIngredient}, {@code PartialNBTIngredient}, a mod's own); on
 * 1.21.1 most are a plain {@code Ingredient} carrying an {@code ICustomIngredient}. Code written for Forge told them apart by class
 * ({@code ingredient.getClass() == Ingredient.class} meant "vanilla"), and mixins into Forge's classes added methods to them.
 */
public final class IngredientClasses1201 {
    /**
     * Compared by name: every {@code getClass()} of legacy code comes here, also in mixin config plugins that run while Mixin prepares its configs.
     * Reading {@code Ingredient.class} there loads {@code Ingredient} before the mixins into it are ready (Mixin then refuses them: "loaded too early").
     */
    private static final String INGREDIENT = "net.minecraft.world.item.crafting.Ingredient";

    private IngredientClasses1201() {}

    /**
     * {@code getClass()} of legacy code: a plain {@code Ingredient} carrying a custom ingredient answers the custom part's class (the 1.21.1 class of the
     * Forge subclass it was: {@code CompoundIngredient}, the data-component ingredient of the NBT ones, a native mod's own); everything else its own class.
     * A legacy subclass of the layer's {@code AbstractIngredient} is its own class already.
     */
    public static Class<?> classOf(Object o) {
        Class<?> c = o.getClass();
        if (c.getName().equals(INGREDIENT)) {
            Object part = customPart(o);
            if (part != null) return part.getClass();
        }
        return c;
    }

    /**
     * What {@code instanceof CompoundIngredient} (and the cast after it) of legacy code looks at: the custom part of a plain {@code Ingredient}, else the
     * object itself. NeoForge's compound, difference and intersection ingredients are such parts and no {@code Ingredient} is ever one.
     */
    public static Object part(Object o) {
        Object part = customPart(o);
        return part != null ? part : o;
    }

    /** The custom part of a plain {@code Ingredient} that carries one, or null (a vanilla ingredient, a legacy subclass, or no ingredient at all). */
    public static Object customPart(Object o) {
        if (o == null || !o.getClass().getName().equals(INGREDIENT)) return null;
        Ingredient i = (Ingredient) o;
        return i.isCustom() ? i.getCustomIngredient() : null;
    }
}
