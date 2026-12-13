package org.kylepitcock.legacyconnector.compat.thaumcraft;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.entity.player.Player;
import org.kylepitcock.legacyconnector.api.LegacyVersion;
import org.kylepitcock.legacyconnector.api.internal.Convert;
import org.kylepitcock.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Thaumcraft 6 table taking Thaumcraft 4's arcane recipes; loader side: {@code transform/compat/ArcaneTableMerge}).
 * Thaumcraft 4 and 6 run side by side; their arcane tables work differently, so the newer one (TC6's Arcane Workbench) is the table, and
 * the older mechanic is added to it:
 *
 * <ul>
 *   <li>A grid TC6 has no recipe for is matched against TC4's arcane recipes by TC4 itself ({@code findMatchingArcaneRecipe}, with TC4's
 *       research check for the player).</li>
 *   <li>TC4's cost is paid TC4's way: the aspect vis TC4 asks for ({@code findMatchingArcaneRecipeAspects}, discounts included) comes
 *       out of a TC4 wand in the player's inventory ({@code ItemWandCasting.consumeAllVisCrafting}). The result shows only while a wand
 *       can pay it. TC6's aura and crystals are not touched by such a craft.</li>
 *   <li>The result is TC4's, as the newer version's item where the two versions have the same item (core/VersionTwins).</li>
 * </ul>
 *
 * The TC4 recipe reaches TC6's code as a stand-in {@code IArcaneRecipe} with no vis and no crystals and a research key the hook answers.
 */
public final class Tc4ArcaneInTc6 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/ThaumcraftTables");
    /** Research key of a stand-in recipe: its research was TC4's, already checked. */
    static final String MARKER = "legacyconnector:thaumcraft4";
    /** Package prefixes a side-by-side Thaumcraft 4 may have (relocated, or not when the 1.12.2 copy was the one relocated). */
    private static final String[] PREFIXES = {"legacyconnector_relocated.sbs_1_7_10.", ""};

    private static final Map<Class<?>, Method> OWN = new ConcurrentHashMap<>();
    private static volatile Tc4 tc4;
    private static volatile boolean tc4Missing;
    private static boolean warned;

    private Tc4ArcaneInTc6() {}

    /** TC6's container: the recipe for the grid (shown result). */
    public static Object find(Object grid, Object player, Class<?> manager) {
        return match(grid, player, manager, false);
    }

    /** TC6's crafting slot: the recipe being taken; a TC4 one is paid from the wand now. */
    public static Object craft(Object grid, Object player, Class<?> manager) {
        return match(grid, player, manager, true);
    }

    /** TC6's research test, with the stand-in recipes' key known. */
    public static boolean knows(Object knowledge, String key) {
        if (MARKER.equals(key)) return true;
        try {
            Method m = knowledge.getClass().getMethod("isResearchKnown", String.class);
            m.setAccessible(true);
            return (Boolean) m.invoke(knowledge, key);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    private static Object match(Object grid, Object player, Class<?> manager, boolean pay) {
        Method own = own(manager);
        try {
            Object recipe = own.invoke(null, grid, player);
            if (recipe != null) return recipe;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Thaumcraft 6 recipe lookup failed", e.getCause() != null ? e.getCause() : e);
        }
        try {
            return older(grid, player, own.getReturnType(), pay);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warned) {
                warned = true;
                LOG.warn("Thaumcraft 4 recipes in the Thaumcraft 6 table: lookup failed ({}); only TC6 recipes are made", e.toString());
            }
            return null;
        }
    }

    private static Method own(Class<?> manager) {
        return OWN.computeIfAbsent(manager, c -> {
            for (Method m : c.getMethods()) {
                if (m.getName().equals("findMatchingArcaneRecipe") && m.getParameterCount() == 2) return m;
            }
            throw new IllegalStateException("no findMatchingArcaneRecipe in " + c.getName());
        });
    }

    /** TC4's recipe for the grid as a stand-in TC6 recipe, or null (no TC4 recipe, or no wand that can pay it). */
    private static Object older(Object grid, Object player, Class<?> arcaneRecipe, boolean pay) throws ReflectiveOperationException {
        Tc4 t = tc4(arcaneRecipe.getClassLoader());
        if (t == null) return null;
        var crafting = (legacyconnector.v1_12_2.net.minecraft.inventory.InventoryCrafting) grid;
        Player modernPlayer = (Player) ((legacyconnector.v1_12_2.net.minecraft.entity.Entity) player).mcc$modern();
        if (modernPlayer == null) return null;
        var legacyPlayer = (legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer)
                org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(modernPlayer);

        // the grid as TC4 reads it: slots 0-8 row by row (the 3x3 part of TC6's table), a wand slot TC4 does not look at here
        var inv = new legacyconnector.v1_7_10.net.minecraft.inventory.InventoryBasic("arcane", false, 11);
        int width = Math.max(1, crafting.getWidth());
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                int at = row * width + col;
                if (col >= width || at >= crafting.getSizeInventory()) continue;
                var stack = crafting.getStackInSlot(at);
                if (stack == null || stack.isEmpty()) continue;
                inv.setInventorySlotContents(row * 3 + col, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(Stacks1122.toModern(stack).copy()));
            }
        }
        Object result = t.findRecipe.invoke(null, inv, legacyPlayer);
        if (result == null) return null;
        Object aspects = t.findAspects.invoke(null, inv, legacyPlayer);
        if (aspects != null && (Integer) t.size.invoke(aspects) > 0 && !payFromWand(t, modernPlayer, legacyPlayer, aspects, pay)) return null;

        var modernResult = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern((legacyconnector.v1_7_10.net.minecraft.item.ItemStack) result).copy();
        if (modernResult.isEmpty()) return null;
        modernResult = org.kylepitcock.legacyconnector.core.VersionTwins.result(modernResult);
        var newer = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) Convert.itemToLegacy(modernResult, LegacyVersion.V1_12_2);
        return standIn(arcaneRecipe, newer, crafting.getSizeInventory());
    }

    /** The first TC4 wand in the player's inventory that holds the vis; paid when {@code pay}. */
    private static boolean payFromWand(Tc4 t, Player modern, Object legacyPlayer, Object aspects, boolean pay) throws ReflectiveOperationException {
        var items = modern.getInventory();
        for (int slot = 0; slot < items.getContainerSize(); slot++) {
            var stack = items.getItem(slot);
            if (stack.isEmpty()) continue;
            var legacy = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$wrap(stack);
            if (legacy == null || legacy.getItem() == null || !t.wand.isInstance(legacy.getItem())) continue;
            if (!(Boolean) t.consume.invoke(legacy.getItem(), legacy, legacyPlayer, aspects, false)) continue;
            if (pay) {
                t.consume.invoke(legacy.getItem(), legacy, legacyPlayer, aspects, true);
                var after = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacy);
                if (after != stack) items.setItem(slot, after.copy()); // the wand's vis lives in its tag
            }
            return true;
        }
        return false;
    }

    /** A TC6 {@code IArcaneRecipe} standing for the TC4 recipe: its result, no vis, no crystals, the marker research. */
    private static Object standIn(Class<?> arcaneRecipe, legacyconnector.v1_12_2.net.minecraft.item.ItemStack result, int gridSize)
            throws ReflectiveOperationException {
        Class<?> aspectList = arcaneRecipe.getMethod("getCrystals").getReturnType();
        Object noCrystals = aspectList.getConstructor().newInstance();
        return Proxy.newProxyInstance(arcaneRecipe.getClassLoader(), new Class<?>[] {arcaneRecipe}, (proxy, method, args) -> switch (method.getName()) {
            case "matches", "canFit", "isDynamic" -> true;
            case "getCraftingResult", "getRecipeOutput" -> result.copy();
            case "getRemainingItems" -> legacyconnector.v1_12_2.net.minecraft.util.NonNullList.withSize(gridSize, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY);
            case "getIngredients" -> legacyconnector.v1_12_2.net.minecraft.util.NonNullList.create();
            case "getGroup" -> "";
            case "getVis" -> 0;
            case "getCrystals" -> noCrystals;
            case "getResearch" -> MARKER;
            case "setRegistryName" -> proxy;
            case "hashCode" -> System.identityHashCode(proxy);
            case "equals" -> args != null && args.length == 1 && args[0] == proxy;
            case "toString" -> "Thaumcraft 4 arcane recipe for " + result;
            default -> zero(method.getReturnType());
        });
    }

    private static Object zero(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == long.class) return 0L;
        if (type == short.class) return (short) 0;
        if (type == byte.class) return (byte) 0;
        if (type == char.class) return (char) 0;
        return null;
    }

    /** Thaumcraft 4's crafting manager and wand, found next to TC6 (relocated or not). */
    private record Tc4(Method findRecipe, Method findAspects, Class<?> wand, Method consume, Method size) {}

    private static Tc4 tc4(ClassLoader loader) {
        Tc4 t = tc4;
        if (t != null || tc4Missing) return t;
        synchronized (Tc4ArcaneInTc6.class) {
            if (tc4 != null || tc4Missing) return tc4;
            for (String prefix : PREFIXES) {
                try {
                    Class<?> manager = Class.forName(prefix + "thaumcraft.common.lib.crafting.ThaumcraftCraftingManager", false, loader);
                    Method recipe = manager.getMethod("findMatchingArcaneRecipe", legacyconnector.v1_7_10.net.minecraft.inventory.IInventory.class,
                            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class);
                    Method aspects = manager.getMethod("findMatchingArcaneRecipeAspects", legacyconnector.v1_7_10.net.minecraft.inventory.IInventory.class,
                            legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class);
                    Class<?> wand = Class.forName(prefix + "thaumcraft.common.items.wands.ItemWandCasting", false, loader);
                    Method consume = null;
                    for (Method m : wand.getMethods()) {
                        if (m.getName().equals("consumeAllVisCrafting") && m.getParameterCount() == 4) consume = m;
                    }
                    if (consume == null) continue;
                    Method size = aspects.getReturnType().getMethod("size");
                    tc4 = new Tc4(recipe, aspects, wand, consume, size);
                    LOG.info("Thaumcraft 6's Arcane Workbench also makes Thaumcraft 4's arcane recipes (paid with a Thaumcraft 4 wand)");
                    return tc4;
                } catch (ClassNotFoundException | NoSuchMethodException | LinkageError e) {
                    // not this prefix (or that class is TC6's)
                }
            }
            tc4Missing = true;
            return null;
        }
    }
}
