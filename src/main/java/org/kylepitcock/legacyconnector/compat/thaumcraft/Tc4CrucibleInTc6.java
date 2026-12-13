package org.kylepitcock.legacyconnector.compat.thaumcraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.kylepitcock.legacyconnector.api.LegacyVersion;
import org.kylepitcock.legacyconnector.api.internal.Convert;
import org.kylepitcock.legacyconnector.core.VersionTwins;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Thaumcraft 6's crucible making Thaumcraft 4's crucible recipes; loader side: {@code transform/compat/CrucibleInfusionMerge}).
 * The crucible works the same way in both versions, so TC6's crucible is the crucible and TC4's recipes are merged into it: when TC6 has
 * no recipe for the catalyst and the crucible's aspects, TC4 looks for one itself ({@code findMatchingCrucibleRecipe}, with TC4's research
 * check for the player). Aspects match by name; an aspect TC6 no longer has cannot be in a TC6 crucible, so a TC4 recipe asking for one
 * stays TC4's. The result is TC4's, as the newer version's item where both versions have it (core/VersionTwins); TC6 then takes the
 * recipe's aspects out of the crucible as for its own recipes.
 *
 * <p>Infusion changed between the versions, so TC6's matrix runs TC4's infusion recipes TC6's way: when TC6 has no recipe for the central
 * item and the pedestals, TC4 looks for one (with its research check); it reaches TC6 as a TC6 infusion with TC4's result, essentia and
 * instability, and TC6's matrix does the rest (essentia from jars, its stabilizers, its instability events). TC4 recipes that change the
 * central item's NBT (the result is a tag, not an item) and TC4's infusion enchanting stay TC4's.
 */
public final class Tc4CrucibleInTc6 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ThaumcraftCrucible");
    private static final String[] PREFIXES = {"legacyconnector_relocated.sbs_1_7_10.", ""};
    private static final Map<Class<?>, Method> OWN = new ConcurrentHashMap<>();
    private static volatile Object[] tc4; // {find method, Aspect class, AspectList class, recipe aspects field}
    private static volatile boolean tc4Missing;
    private static boolean warned;

    private Tc4CrucibleInTc6() {}

    /** TC6's crucible: the recipe for this item thrown into these aspects. */
    public static Object find(Object player, Object aspects, Object item, Class<?> manager) {
        Method own = OWN.computeIfAbsent(manager, Tc4CrucibleInTc6::own);
        try {
            Object recipe = own.invoke(null, player, aspects, item);
            if (recipe != null || player == null || aspects == null) return recipe;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Thaumcraft 6 crucible lookup failed", e.getCause() != null ? e.getCause() : e);
        }
        try {
            return older(player, aspects, item, own.getReturnType(), manager);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                LOG.warn("Thaumcraft 4 recipes in the Thaumcraft 6 crucible: lookup failed ({}); only TC6 recipes are made", e.toString());
            }
            return null;
        }
    }

    private static final Map<Class<?>, Method> OWN_INFUSION = new ConcurrentHashMap<>();
    private static volatile Method tc4Infusion;

    /** TC6's infusion matrix: the recipe for the central item and these pedestal items. */
    public static Object infusion(Object components, Object central, Object player, Class<?> manager) {
        Method own = OWN_INFUSION.computeIfAbsent(manager, m -> named(m, "findMatchingInfusionRecipe"));
        try {
            Object recipe = own.invoke(null, components, central, player);
            if (recipe != null || player == null) return recipe;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Thaumcraft 6 infusion lookup failed", e.getCause() != null ? e.getCause() : e);
        }
        try {
            return olderInfusion((java.util.List<?>) components, central, player, own.getReturnType(), manager);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                LOG.warn("Thaumcraft 4 recipes in the Thaumcraft 6 infusion matrix: lookup failed ({}); only TC6 recipes are made", e.toString());
            }
            return null;
        }
    }

    private static Method named(Class<?> manager, String name) {
        for (Method m : manager.getMethods()) if (m.getName().equals(name) && m.getParameterCount() == 3) return m;
        throw new IllegalStateException("no " + name + " in " + manager.getName());
    }

    private static Object olderInfusion(java.util.List<?> components, Object central, Object player, Class<?> recipeType, Class<?> manager6)
            throws ReflectiveOperationException {
        Object[] t = tc4();
        if (t == null || !(central instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack middle) || middle.isEmpty()) return null;
        Method find = tc4Infusion;
        if (find == null) {
            Class<?> manager4 = ((Method) t[0]).getDeclaringClass();
            find = manager4.getMethod("findMatchingInfusionRecipe", java.util.ArrayList.class, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class,
                    legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class);
            tc4Infusion = find;
        }
        var modernPlayer = (net.minecraft.world.entity.player.Player) ((legacyconnector.v1_12_2.net.minecraft.entity.Entity) player).mcc$modern();
        if (modernPlayer == null) return null;
        Object player4 = org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(modernPlayer);
        java.util.ArrayList<Object> comps4 = new java.util.ArrayList<>();
        java.util.List<Object> comps6 = new java.util.ArrayList<>();
        for (Object c : components) {
            if (!(c instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) || s.isEmpty()) continue;
            comps4.add(Convert.itemToLegacy(Convert.itemFromLegacy(s).copy(), LegacyVersion.V1_7_10));
            comps6.add(s.copy());
        }
        Object central4 = Convert.itemToLegacy(Convert.itemFromLegacy(middle).copy(), LegacyVersion.V1_7_10);
        Object recipe4 = find.invoke(null, comps4, central4, player4);
        if (recipe4 == null) return null;
        Class<?> stack4 = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class;
        Object out4 = recipe4.getClass().getMethod("getRecipeOutput", stack4).invoke(recipe4, central4);
        if (!(out4 instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack o) || o.getItem() == null) return null; // NBT results stay TC4's
        var result = VersionTwins.result(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(o).copy());
        Object result12 = Convert.itemToLegacy(result, LegacyVersion.V1_12_2);
        Object list6 = aspects6((Object) recipe4.getClass().getMethod("getAspects", stack4).invoke(recipe4, central4), manager6);
        if (list6 == null) return null;
        int instability = (Integer) recipe4.getClass().getMethod("getInstability", stack4).invoke(recipe4, central4);
        Object centralCopy = middle.copy();
        ((legacyconnector.v1_12_2.net.minecraft.item.ItemStack) centralCopy).setCount(1);
        for (Object c : comps6) ((legacyconnector.v1_12_2.net.minecraft.item.ItemStack) c).setCount(1);
        return recipeType.getConstructor(String.class, Object.class, int.class, list6.getClass(), Object.class, Object[].class)
                .newInstance(Tc4ArcaneInTc6.MARKER, result12, instability, list6, centralCopy, comps6.toArray());
    }

    /** A TC4 aspect list as TC6's, by name; null when TC6 lacks one of its aspects. */
    private static Object aspects6(Object list4, Class<?> manager6) throws ReflectiveOperationException {
        String prefix6 = manager6.getName().substring(0, manager6.getName().length() - "thaumcraft.common.lib.crafting.ThaumcraftCraftingManager".length());
        ClassLoader loader = manager6.getClassLoader();
        Class<?> aspect6 = Class.forName(prefix6 + "thaumcraft.api.aspects.Aspect", true, loader);
        Class<?> list6Type = Class.forName(prefix6 + "thaumcraft.api.aspects.AspectList", true, loader);
        Object list6 = list6Type.getConstructor().newInstance();
        if (list4 == null) return list6;
        Method add6 = list6Type.getMethod("add", aspect6, int.class);
        Method getAspect6 = aspect6.getMethod("getAspect", String.class);
        for (Object a : (Object[]) list4.getClass().getMethod("getAspects").invoke(list4)) {
            if (a == null) continue;
            Object a6 = getAspect6.invoke(null, (String) a.getClass().getMethod("getTag").invoke(a));
            if (a6 == null) return null;
            add6.invoke(list6, a6, (Integer) list4.getClass().getMethod("getAmount", a.getClass()).invoke(list4, a));
        }
        return list6;
    }

    private static Method own(Class<?> manager) {
        for (Method m : manager.getMethods()) {
            if (m.getName().equals("findMatchingCrucibleRecipe") && m.getParameterCount() == 3) return m;
        }
        throw new IllegalStateException("no findMatchingCrucibleRecipe in " + manager.getName());
    }

    private static Object[] tc4() {
        if (tc4 != null || tc4Missing) return tc4;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        for (String p : PREFIXES) {
            try {
                Class<?> manager = Class.forName(p + "thaumcraft.common.lib.crafting.ThaumcraftCraftingManager", true, loader);
                Method find = manager.getMethod("findMatchingCrucibleRecipe", String.class,
                        Class.forName(p + "thaumcraft.api.aspects.AspectList", true, loader), legacyconnector.v1_7_10.net.minecraft.item.ItemStack.class);
                Class<?> aspect = Class.forName(p + "thaumcraft.api.aspects.Aspect", true, loader);
                Class<?> list = Class.forName(p + "thaumcraft.api.aspects.AspectList", true, loader);
                Field recipeAspects = Class.forName(p + "thaumcraft.api.crafting.CrucibleRecipe", true, loader).getField("aspects");
                tc4 = new Object[] {find, aspect, list, recipeAspects};
                return tc4;
            } catch (ReflectiveOperationException | LinkageError e) {
                // not this prefix (TC6's own manager takes a player, not a name)
            }
        }
        tc4Missing = true;
        return null;
    }

    private static Object older(Object player, Object aspects6, Object item, Class<?> recipeType, Class<?> manager6) throws ReflectiveOperationException {
        Object[] t = tc4();
        if (t == null || !(item instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack stack) || stack.isEmpty()) return null;
        String name = (String) player.getClass().getMethod("getName").invoke(player);
        // TC6's aspects as TC4's, by name
        Object list4 = ((Class<?>) t[2]).getConstructor().newInstance();
        Method add4 = list4.getClass().getMethod("add", (Class<?>) t[1], int.class);
        Method getAspect4 = ((Class<?>) t[1]).getMethod("getAspect", String.class);
        for (Object a : (Object[]) aspects6.getClass().getMethod("getAspects").invoke(aspects6)) {
            if (a == null) continue;
            Object a4 = getAspect4.invoke(null, (String) a.getClass().getMethod("getTag").invoke(a));
            int amount = (Integer) aspects6.getClass().getMethod("getAmount", a.getClass()).invoke(aspects6, a);
            if (a4 != null && amount > 0) add4.invoke(list4, a4, amount);
        }
        var modern = Convert.itemFromLegacy(stack).copyWithCount(1);
        Object legacyItem = Convert.itemToLegacy(modern, LegacyVersion.V1_7_10);
        Object recipe4 = ((Method) t[0]).invoke(null, name, list4, legacyItem);
        if (recipe4 == null) return null;
        // the result, as the newer version's item
        Object out4 = recipe4.getClass().getMethod("getRecipeOutput").invoke(recipe4);
        if (!(out4 instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemStack o) || o.getItem() == null) return null;
        var result = VersionTwins.result(legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(o).copy());
        Object result12 = Convert.itemToLegacy(result, LegacyVersion.V1_12_2);
        // TC4's recipe aspects as TC6's, by name (null: TC6 cannot hold one of them)
        Object list6 = aspects6(((Field) t[3]).get(recipe4), manager6);
        if (list6 == null) return null;
        Object catalyst = stack.copy();
        ((legacyconnector.v1_12_2.net.minecraft.item.ItemStack) catalyst).setCount(1);
        return recipeType.getConstructor(String.class, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class, Object.class, list6.getClass())
                .newInstance(Tc4ArcaneInTc6.MARKER, result12, catalyst, list6);
    }
}
