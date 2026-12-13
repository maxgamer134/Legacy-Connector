package org.kylepitcock.legacyconnector.compat.thermalexpansion;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylepitcock.legacyconnector.compat.machines.Alloying;

/**
 * Thermal Expansion 1.7.10's Induction Smelter as an {@link Alloying} machine ({@code SmelterManager}). Only its alloys are shared: a
 * recipe with a flux input (sand, soul sand: ore smelting) is the smelter's own.
 */
public final class InductionSmelter1710 implements Alloying.Machine {
    private static final String MANAGER = "cofh.thermalexpansion.util.crafting.SmelterManager";
    private Class<?> manager;

    public static void register() {
        Alloying.register(new InductionSmelter1710());
    }

    private Class<?> manager() throws ClassNotFoundException {
        if (manager == null) manager = Class.forName(MANAGER, true, Thread.currentThread().getContextClassLoader());
        return manager;
    }

    @Override
    public String name() {
        return "Thermal Expansion Induction Smelter";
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

    private boolean flux(ItemStack s) throws ReflectiveOperationException {
        return (Boolean) manager().getMethod("isItemFlux", ItemStack.class).invoke(null, s);
    }

    @Override
    public List<Alloying.Alloy> recipes() {
        List<Alloying.Alloy> out = new ArrayList<>();
        try {
            for (Object r : (Object[]) manager().getMethod("getRecipeList").invoke(null)) {
                Class<?> c = r.getClass();
                ItemStack a = (ItemStack) c.getMethod("getPrimaryInput").invoke(r);
                ItemStack b = (ItemStack) c.getMethod("getSecondaryInput").invoke(r);
                ItemStack result = (ItemStack) c.getMethod("getPrimaryOutput").invoke(r);
                if (a == null || b == null || result == null || flux(a) || flux(b)) continue;
                out.add(new Alloying.Alloy(List.of(a, b), result, name()));
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    @Override
    public boolean accepts(Alloying.Alloy alloy) {
        if (alloy.inputs().size() != 2) return true; // two slots: cannot make it
        try {
            return (Boolean) manager().getMethod("recipeExists", ItemStack.class, ItemStack.class).invoke(null, alloy.inputs().get(0), alloy.inputs().get(1));
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    @Override
    public boolean add(Alloying.Alloy alloy) {
        try {
            int energy = manager().getField("DEFAULT_ENERGY").getInt(null);
            return Boolean.TRUE.equals(manager().getMethod("addRecipe", int.class, ItemStack.class, ItemStack.class, ItemStack.class)
                    .invoke(null, energy, alloy.inputs().get(0), alloy.inputs().get(1), alloy.output()));
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
