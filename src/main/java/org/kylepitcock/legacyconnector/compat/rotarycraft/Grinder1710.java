package org.kylepitcock.legacyconnector.compat.rotarycraft;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylepitcock.legacyconnector.compat.machines.Crushing;

/**
 * RotaryCraft 1.7.10's Grinder as a {@link Crushing} machine, through {@code RecipesGrinder} (its {@code addAPIRecipe} is the entry
 * add-ons use). The grinder has one output, so a recipe's second output is dropped.
 */
public final class Grinder1710 implements Crushing.Machine {
    private static final String RECIPES = "Reika.RotaryCraft.Auxiliary.RecipeManagers.RecipesGrinder";
    private Object grinder;

    public static void register() {
        Crushing.register(new Grinder1710());
    }

    private Object grinder() throws ReflectiveOperationException {
        if (grinder == null) {
            Class<?> c = Class.forName(RECIPES, true, Thread.currentThread().getContextClassLoader());
            grinder = c.getMethod("getRecipes").invoke(null);
        }
        return grinder;
    }

    @Override
    public String name() {
        return "RotaryCraft Grinder";
    }

    @Override
    public boolean available() {
        try {
            return grinder() != null;
        } catch (ReflectiveOperationException | LinkageError e) {
            return false;
        }
    }

    @Override
    public List<Crushing.Recipe> recipes() {
        List<Crushing.Recipe> out = new ArrayList<>();
        try {
            Object g = grinder();
            Collection<?> inputs = (Collection<?>) g.getClass().getMethod("getAllGrindables").invoke(g);
            var result = g.getClass().getMethod("getGrindingResult", ItemStack.class);
            for (Object o : inputs) {
                if (!(o instanceof ItemStack in)) continue;
                Object res = result.invoke(g, in);
                if (res instanceof ItemStack main) out.add(new Crushing.Recipe(in, main, null, 0, name()));
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    @Override
    public boolean accepts(ItemStack input) {
        try {
            Object g = grinder();
            return (Boolean) g.getClass().getMethod("isGrindable", ItemStack.class).invoke(g, input);
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    @Override
    public boolean add(Crushing.Recipe r) {
        try {
            Object g = grinder();
            g.getClass().getMethod("addAPIRecipe", ItemStack.class, ItemStack.class).invoke(g, r.input(), r.output());
            return accepts(r.input());
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
