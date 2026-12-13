package org.kylepitcock.legacyconnector.compat.thermalexpansion;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylepitcock.legacyconnector.compat.machines.Crushing;

/**
 * Thermal Expansion 1.7.10's Pulverizer as a {@link Crushing} machine, through its own {@code PulverizerManager} API (the one its
 * IMC messages and add-ons use). Ore-like recipes (more than one output) cost its default energy, the rest 60 % of it, as TE's own
 * ingot -> dust recipes do.
 */
public final class Pulverizer1710 implements Crushing.Machine {
    private static final String MANAGER = "cofh.thermalexpansion.util.crafting.PulverizerManager";
    private Class<?> manager;

    public static void register() {
        Crushing.register(new Pulverizer1710());
        OwnOreRules1710.register();
    }



    private Class<?> manager() throws ClassNotFoundException {
        if (manager == null) manager = Class.forName(MANAGER, true, Thread.currentThread().getContextClassLoader());
        return manager;
    }

    @Override
    public String name() {
        return "Thermal Expansion Pulverizer";
    }

    @Override
    public boolean available() {
        try {
            manager();
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    @Override
    public List<Crushing.Recipe> recipes() {
        List<Crushing.Recipe> out = new ArrayList<>();
        try {
            Object[] list = (Object[]) manager().getMethod("getRecipeList").invoke(null);
            for (Object r : list) {
                Class<?> c = r.getClass();
                ItemStack in = (ItemStack) call(c, r, "getInput");
                ItemStack main = (ItemStack) call(c, r, "getPrimaryOutput");
                ItemStack second = (ItemStack) call(c, r, "getSecondaryOutput");
                int chance = second == null ? 0 : (Integer) call(c, r, "getSecondaryOutputChance");
                out.add(new Crushing.Recipe(in, main, second, chance, name()));
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static Object call(Class<?> c, Object target, String method) throws ReflectiveOperationException {
        Method m = c.getMethod(method);
        m.setAccessible(true);
        return m.invoke(target);
    }

    @Override
    public boolean accepts(ItemStack input) {
        try {
            return (Boolean) manager().getMethod("recipeExists", ItemStack.class).invoke(null, input);
        } catch (ReflectiveOperationException e) {
            return true; // unknown: never add
        }
    }

    @Override
    public boolean add(Crushing.Recipe r) {
        try {
            int energy = manager().getField("DEFAULT_ENERGY").getInt(null);
            if (legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(r.output()) <= 1) energy = energy * 6 / 10;
            Object ok;
            if (r.secondary() == null) {
                ok = manager().getMethod("addRecipe", int.class, ItemStack.class, ItemStack.class).invoke(null, energy, r.input(), r.output());
            } else {
                ok = manager().getMethod("addRecipe", int.class, ItemStack.class, ItemStack.class, ItemStack.class, int.class)
                        .invoke(null, energy, r.input(), r.output(), r.secondary(), Math.max(1, Math.min(100, r.chance())));
            }
            return Boolean.TRUE.equals(ok);
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
