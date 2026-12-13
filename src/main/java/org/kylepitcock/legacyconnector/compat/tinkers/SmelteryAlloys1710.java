package org.kylepitcock.legacyconnector.compat.tinkers;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraftforge.fluids.FluidStack;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import org.kylepitcock.legacyconnector.compat.machines.Alloying;

/**
 * Tinkers' Construct 1.7.10's smeltery as an {@link Alloying} machine. Its alloys are fluid mixes ({@code Smeltery.getAlloyList()}); one
 * becomes an item alloy when every fluid casts into an ingot on the casting table (144 mB), with the ratio reduced to whole ingots. An item
 * alloy is added as an alloy mix when every ingot melts into a fluid ({@code Smeltery.getSmelteryResult}).
 */
public final class SmelteryAlloys1710 implements Alloying.Machine {
    private static final int INGOT = 144;
    private Class<?> smeltery;

    public static void register() {
        Alloying.register(new SmelteryAlloys1710());
    }

    private Class<?> smeltery() throws ClassNotFoundException {
        if (smeltery == null) smeltery = Class.forName("tconstruct.library.crafting.Smeltery", true, Thread.currentThread().getContextClassLoader());
        return smeltery;
    }

    @Override
    public String name() {
        return "Tinkers' Construct Smeltery";
    }

    @Override
    public boolean available() {
        try {
            smeltery();
            return true;
        } catch (ClassNotFoundException | LinkageError e) {
            return false;
        }
    }

    /** Fluid name -> the ingot its 144 mB cast into on the casting table. */
    private Map<String, ItemStack> ingotsByFluid() throws ReflectiveOperationException {
        Map<String, ItemStack> out = new HashMap<>();
        Class<?> registry = Class.forName("tconstruct.library.TConstructRegistry", true, smeltery().getClassLoader());
        Object table = registry.getMethod("getTableCasting").invoke(null);
        for (Object r : (List<?>) table.getClass().getMethod("getCastingRecipes").invoke(table)) {
            FluidStack metal = (FluidStack) r.getClass().getField("castingMetal").get(r);
            ItemStack output = (ItemStack) r.getClass().getField("output").get(r);
            if (metal == null || output == null || metal.amount != INGOT || metal.getFluid() == null || !isIngot(output)) continue;
            out.putIfAbsent(metal.getFluid().getName(), output);
        }
        return out;
    }

    private static boolean isIngot(ItemStack s) {
        for (int id : OreDictionary.getOreIDs(s)) if (OreDictionary.getOreName(id).startsWith("ingot")) return true;
        return false;
    }

    @Override
    public List<Alloying.Alloy> recipes() {
        List<Alloying.Alloy> out = new ArrayList<>();
        try {
            Map<String, ItemStack> ingots = ingotsByFluid();
            for (Object mix : (List<?>) smeltery().getMethod("getAlloyList").invoke(null)) {
                FluidStack result = (FluidStack) mix.getClass().getField("result").get(mix);
                List<?> mixers = (List<?>) mix.getClass().getField("mixers").get(mix);
                int g = result.amount;
                for (Object o : mixers) g = gcd(g, ((FluidStack) o).amount);
                if (g <= 0) continue;
                ItemStack outIngot = result.getFluid() == null ? null : ingots.get(result.getFluid().getName());
                if (outIngot == null) continue;
                List<ItemStack> inputs = new ArrayList<>();
                int total = 0;
                for (Object o : mixers) {
                    FluidStack f = (FluidStack) o;
                    ItemStack ingot = f.getFluid() == null ? null : ingots.get(f.getFluid().getName());
                    if (ingot == null) {
                        inputs = null;
                        break;
                    }
                    int n = f.amount / g;
                    total += n;
                    inputs.add(Alloying.withCount(ingot, n));
                }
                int made = result.amount / g;
                if (inputs == null || total > 9 || made > 64) continue;
                out.add(new Alloying.Alloy(inputs, Alloying.withCount(outIngot, made), name()));
            }
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new IllegalStateException(e);
        }
        return out;
    }

    private static int gcd(int a, int b) {
        return b == 0 ? a : gcd(b, a % b);
    }

    private FluidStack melt(ItemStack s) throws ReflectiveOperationException {
        return (FluidStack) smeltery().getMethod("getSmelteryResult", ItemStack.class).invoke(null, Alloying.withCount(s, 1));
    }

    @Override
    public boolean accepts(Alloying.Alloy alloy) {
        try {
            FluidStack result = melt(alloy.output());
            if (result == null || result.getFluid() == null) return true; // the output does not melt: cannot make it
            for (Object mix : (List<?>) smeltery().getMethod("getAlloyList").invoke(null)) {
                FluidStack r = (FluidStack) mix.getClass().getField("result").get(mix);
                if (r != null && r.getFluid() == result.getFluid()) return true;
            }
            return false;
        } catch (ReflectiveOperationException e) {
            return true;
        }
    }

    @Override
    public boolean add(Alloying.Alloy alloy) {
        try {
            FluidStack result = melt(alloy.output());
            if (result == null || result.getFluid() == null) return false;
            Object mixers = Array.newInstance(FluidStack.class, alloy.inputs().size());
            int i = 0;
            for (ItemStack in : alloy.inputs()) {
                FluidStack f = melt(in);
                if (f == null || f.getFluid() == null) return false;
                // per ingot of the item's own melting value (a dust melts to less than an ingot)
                Array.set(mixers, i++, new FluidStack(f.getFluid(), f.amount * Alloying.count(in)));
            }
            Method add = smeltery().getMethod("addAlloyMixing", FluidStack.class, mixers.getClass());
            add.invoke(null, new FluidStack(result.getFluid(), result.amount * Alloying.count(alloy.output())), mixers);
            return true;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
