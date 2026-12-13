package org.kylepitcock.legacyconnector.compat.tinkers;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidRegistry;
import org.kylepitcock.legacyconnector.api.LegacyVersion;
import org.kylepitcock.legacyconnector.api.internal.Convert;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Tinkers' Construct 1.7.10 and 1.12.2 side by side; keyed by package names, easy to remove). The smeltery's mechanics did
 * not change between the versions (melting by temperature, alloying fluid mixes, casting on tables and basins, fuels), so they are merged
 * into the newer smeltery: everything Tinkers 1.7.10 and its add-ons registered is registered with Tinkers 1.12.2 too, unless 1.12.2 has
 * its own recipe for the same thing (the newer one wins). Items of 1.7.10 that are one item with a 1.12.2 one (core/VersionTwins) are
 * the 1.12.2 item; 1.7.10 molten fluids become the 1.12.2 fluid of the same metal ({@code iron.molten} is {@code iron}).
 */
public final class TinkersSmelteryMerge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TinkersSmeltery");
    private static final String[] OLD = {"legacyconnector_relocated.sbs_1_7_10.tconstruct.library.", "tconstruct.library."};
    private static final String[] NEW = {"slimeknights.tconstruct.library.", "legacyconnector_relocated.sbs_1_12_2.slimeknights.tconstruct.library."};

    private TinkersSmelteryMerge() {}

    /** After every legacy postInit, once the 1.12.2 fluids have modern fluids. */
    public static void apply() {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        Class<?> oldRegistry = find(loader, OLD, "TConstructRegistry");
        Class<?> oldSmeltery = find(loader, OLD, "crafting.Smeltery");
        Class<?> newRegistry = find(loader, NEW, "TinkerRegistry");
        if (oldRegistry == null || oldSmeltery == null || newRegistry == null) return;
        if (!oldSmeltery.getName().contains("tconstruct.library.crafting") || newRegistry == oldRegistry) return;
        int[] counts = new int[5]; // melting, casting, alloys, fuels, skipped
        try {
            melting(oldSmeltery, newRegistry, counts);
            casting(oldRegistry, newRegistry, counts);
            alloys(oldSmeltery, newRegistry, counts);
            fuels(oldSmeltery, newRegistry, counts);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("Merging the Tinkers' Construct 1.7.10 smeltery into 1.12.2 stopped: {}", e.toString());
        }
        LOG.info("Tinkers' Construct 1.7.10 smeltery merged into 1.12.2: {} melting, {} casting, {} alloy(s), {} fuel(s); {} left out (1.12.2 has its own, or no 1.12.2 fluid)",
                counts[0], counts[1], counts[2], counts[3], counts[4]);
    }

    private static Class<?> find(ClassLoader loader, String[] prefixes, String name) {
        for (String p : prefixes) {
            try {
                return Class.forName(p + name, true, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                // next prefix
            }
        }
        return null;
    }

    private static final Class<?> STACK = legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class;
    private static final Class<?> FLUID = legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid.class;
    private static final Class<?> FLUID_STACK = legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack.class;

    private static void melting(Class<?> smeltery, Class<?> reg, int[] n) throws ReflectiveOperationException {
        Map<?, ?> melting = (Map<?, ?>) smeltery.getMethod("getSmeltingList").invoke(null);
        Method get = reg.getMethod("getMelting", STACK);
        Method add = reg.getMethod("registerMelting", STACK, FLUID, int.class);
        for (Map.Entry<?, ?> e : melting.entrySet()) {
            var item = (legacyconnector.v1_7_10.net.minecraft.item.Item) field(e.getKey(), "item");
            int meta = (Integer) field(e.getKey(), "meta");
            var result = (legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack) e.getValue();
            var input = item == null ? null : newer(new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(item, 1, meta));
            var fluid = result == null ? null : newer(result.getFluid());
            if (input == null || fluid == null || get.invoke(null, input) != null) {
                n[4]++;
                continue;
            }
            add.invoke(null, input, fluid, result.amount);
            n[0]++;
        }
    }

    private static void casting(Class<?> oldRegistry, Class<?> reg, int[] n) throws ReflectiveOperationException {
        for (boolean basin : new boolean[] {false, true}) {
            Object casting = oldRegistry.getMethod(basin ? "getBasinCasting" : "getTableCasting").invoke(null);
            Method get = reg.getMethod(basin ? "getBasinCasting" : "getTableCasting", STACK, FLUID);
            Method add = reg.getMethod(basin ? "registerBasinCasting" : "registerTableCasting", STACK, STACK, FLUID, int.class);
            for (Object recipe : (Collection<?>) casting.getClass().getMethod("getCastingRecipes").invoke(casting)) {
                var metal = (legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack) field(recipe, "castingMetal");
                var output = (legacyconnector.v1_7_10.net.minecraft.item.ItemStack) field(recipe, "output");
                var cast = (legacyconnector.v1_7_10.net.minecraft.item.ItemStack) field(recipe, "cast");
                var fluid = metal == null ? null : newer(metal.getFluid());
                var out = output == null ? null : newer(output);
                var newCast = cast == null ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.EMPTY : newer(cast);
                if (fluid == null || out == null || newCast == null || get.invoke(null, newCast, fluid) != null) {
                    n[4]++;
                    continue;
                }
                add.invoke(null, out, newCast, fluid, metal.amount);
                n[1]++;
            }
        }
    }

    private static void alloys(Class<?> smeltery, Class<?> reg, int[] n) throws ReflectiveOperationException {
        List<String> known = new ArrayList<>();
        for (Object a : (List<?>) reg.getMethod("getAlloys").invoke(null)) {
            Object result = a.getClass().getMethod("getResult").invoke(a);
            if (result != null) known.add(((legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack) result).getFluid().getName());
        }
        Method add = reg.getMethod("registerAlloy", FLUID_STACK, FLUID_STACK.arrayType());
        for (Object alloy : (List<?>) smeltery.getMethod("getAlloyList").invoke(null)) {
            var result = (legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack) field(alloy, "result");
            var out = result == null ? null : newer(result.getFluid());
            List<Object> inputs = new ArrayList<>();
            boolean ok = out != null && !known.contains(out.getName());
            for (Object mixer : (List<?>) field(alloy, "mixers")) {
                var m = (legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack) mixer;
                var f = newer(m.getFluid());
                if (f == null) ok = false;
                else inputs.add(new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(f, m.amount));
            }
            if (!ok || inputs.size() < 2) {
                n[4]++;
                continue;
            }
            Object array = java.lang.reflect.Array.newInstance(FLUID_STACK, inputs.size());
            for (int i = 0; i < inputs.size(); i++) java.lang.reflect.Array.set(array, i, inputs.get(i));
            add.invoke(null, new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(out, result.amount), array);
            known.add(out.getName());
            n[2]++;
        }
    }

    private static void fuels(Class<?> smeltery, Class<?> reg, int[] n) throws ReflectiveOperationException {
        Field fuels = smeltery.getDeclaredField("smelteryFuels");
        fuels.setAccessible(true);
        Map<?, ?> fuelMap = (Map<?, ?>) fuels.get(smeltery.getField("instance").get(null));
        Method is = reg.getMethod("isSmelteryFuel", FLUID_STACK);
        Method add = reg.getMethod("registerSmelteryFuel", FLUID_STACK, int.class);
        for (Map.Entry<?, ?> e : fuelMap.entrySet()) {
            var f = newer((legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid) e.getKey());
            Integer[] data = (Integer[]) e.getValue();
            if (f == null || data == null || data.length < 2) {
                n[4]++;
                continue;
            }
            var stack = new legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack(f, 50);
            if ((Boolean) is.invoke(null, stack)) {
                n[4]++;
                continue;
            }
            add.invoke(null, stack, data[1]);
            n[3]++;
        }
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        return owner.getClass().getField(name).get(owner);
    }

    /** The 1.12.2 stack for a 1.7.10 one: the paired 1.12.2 item where there is one. */
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack newer(legacyconnector.v1_7_10.net.minecraft.item.ItemStack legacy) {
        var modern = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$toModern(legacy).copy();
        if (modern.isEmpty()) return null;
        modern = org.kylepitcock.legacyconnector.core.VersionTwins.result(modern);
        var out = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) Convert.itemToLegacy(modern, LegacyVersion.V1_12_2);
        return out == null || out.isEmpty() ? null : out;
    }

    /** The 1.12.2 fluid for a 1.7.10 one: the same name, or the name without 1.7.10's ".molten"/"Molten"/".liquid". */
    private static legacyconnector.v1_12_2.net.minecraftforge.fluids.Fluid newer(legacyconnector.v1_7_10.net.minecraftforge.fluids.Fluid fluid) {
        if (fluid == null) return null;
        String name = fluid.getName();
        for (String candidate : new String[] {name.replaceFirst("\\.molten$", ""), name.replaceFirst("\\.liquid$", ""),
                name.replaceFirst("(?i)molten$", ""), name}) {
            var f = FluidRegistry.getFluid(candidate);
            if (f != null) return f;
        }
        return null;
    }
}
