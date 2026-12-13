package org.kylepitcock.legacyconnector.compat.enderio;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import org.kylepitcock.legacyconnector.api.LegacyVersion;
import org.kylepitcock.legacyconnector.api.internal.Convert;
import org.kylepitcock.legacyconnector.compat.machines.Alloying;
import org.kylepitcock.legacyconnector.compat.machines.Crushing;

/**
 * MOD-SPECIFIC (Ender IO 1.7.10 and 1.12.2; keyed by package names, easy to remove). Ender IO's SAG Mills join the pack's shared crushers
 * ({@link Crushing}) and its Alloy Smelters the shared alloy makers ({@link Alloying}), in either version, through Ender IO's own recipe
 * managers: they learn what the other machines make and teach them theirs (ore processing stays each mod's own). The hubs hold 1.7.10
 * stacks; the 1.12.2 machines' stacks go through the modern item both share.
 */
public final class EnderIOHubMachines {
    private static final String[] OLD = {"legacyconnector_relocated.sbs_1_7_10.", ""};
    private static final String[] NEW = {"", "legacyconnector_relocated.sbs_1_12_2."};

    private EnderIOHubMachines() {}

    public static void register() {
        Crushing.register(new SagMill(false));
        Crushing.register(new SagMill(true));
        Alloying.register(new AlloySmelter(false));
        Alloying.register(new AlloySmelter(true));
    }

    // ------------------------------------------------------------------ shared reflection

    private static Class<?> find(String[] prefixes, String name) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        for (String p : prefixes) {
            try {
                return Class.forName(p + name, true, loader);
            } catch (ClassNotFoundException | LinkageError e) {
                // next
            }
        }
        return null;
    }

    private static Object call(Object target, String method, Object... args) throws ReflectiveOperationException {
        for (var m : target.getClass().getMethods()) {
            if (m.getName().equals(method) && m.getParameterCount() == args.length) {
                try {
                    m.setAccessible(true); // a recipe class may be package-private
                    return m.invoke(target, args);
                } catch (IllegalArgumentException e) {
                    // another overload
                }
            }
        }
        throw new NoSuchMethodException(target.getClass().getName() + "." + method);
    }

    private static Object constant(Class<?> enumType, String name) {
        for (Object c : enumType.getEnumConstants()) if (((Enum<?>) c).name().equals(name)) return c;
        throw new IllegalArgumentException(name);
    }

    /** A 1.12.2 stack in the hubs' 1.7.10 form (a copy). */
    private static ItemStack toHub(Object stack12) {
        if (!(stack12 instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) || s.isEmpty()) return null;
        var modern = Convert.itemFromLegacy(s).copy();
        return modern.isEmpty() ? null : ((ItemStack) Convert.itemToLegacy(modern, LegacyVersion.V1_7_10)).copy();
    }

    /** A hub stack as a 1.12.2 stack; null when it has no item. */
    private static legacyconnector.v1_12_2.net.minecraft.item.ItemStack to1122(ItemStack s) {
        if (s == null || s.getItem() == null) return null;
        var modern = ItemStack.mcc$toModern(s).copy();
        if (modern.isEmpty()) return null;
        var out = (legacyconnector.v1_12_2.net.minecraft.item.ItemStack) Convert.itemToLegacy(modern, LegacyVersion.V1_12_2);
        return out == null || out.isEmpty() ? null : out;
    }

    private static ItemStack hub(Object stack, boolean newer) {
        if (newer) return toHub(stack);
        return stack instanceof ItemStack s && s.getItem() != null ? s.copy() : null;
    }

    private static Object machineStack(ItemStack s, boolean newer) {
        return newer ? to1122(s) : s;
    }

    // ------------------------------------------------------------------ SAG Mill

    static final class SagMill implements Crushing.Machine {
        private final boolean newer;
        private Object manager;
        private Class<?> recipe, input, iInput, output, bonus, level;

        SagMill(boolean newer) {
            this.newer = newer;
        }

        private Object manager() throws ReflectiveOperationException {
            if (manager != null) return manager;
            String base = newer ? "crazypants.enderio.base.recipe." : "crazypants.enderio.machine.recipe.";
            String[] p = newer ? NEW : OLD;
            Class<?> m = find(p, newer ? "crazypants.enderio.base.recipe.sagmill.SagMillRecipeManager" : "crazypants.enderio.machine.crusher.CrusherRecipeManager");
            recipe = find(p, base + "Recipe");
            input = find(p, base + "RecipeInput");
            iInput = newer ? find(p, base + "IRecipeInput") : input;
            output = find(p, base + "RecipeOutput");
            bonus = find(p, base + "RecipeBonusType");
            level = newer ? find(p, base + "RecipeLevel") : null;
            if (m == null || recipe == null || input == null || output == null || bonus == null || (newer && (level == null || iInput == null))) {
                throw new ClassNotFoundException("Ender IO SAG Mill");
            }
            // a 1.7.10 copy found under the plain prefix must be the 1.7.10 one (the two versions' managers differ in package)
            manager = m.getMethod("getInstance").invoke(null);
            return manager;
        }

        @Override
        public String name() {
            return "Ender IO " + (newer ? "1.12.2" : "1.7.10") + " SAG Mill";
        }

        @Override
        public boolean available() {
            try {
                manager();
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return false;
            }
        }

        @Override
        public List<Crushing.Recipe> recipes() {
            List<Crushing.Recipe> out = new ArrayList<>();
            try {
                for (Object r : (Iterable<?>) call(manager(), "getRecipes")) {
                    Object[] ins = (Object[]) call(r, "getInputs");
                    Object[] outs = (Object[]) call(r, "getOutputs");
                    if (ins.length != 1 || outs.length == 0) continue;
                    ItemStack in = hub(call(ins[0], "getInput"), newer);
                    ItemStack main = hub(call(outs[0], "getOutput"), newer);
                    if (in == null || main == null) continue;
                    ItemStack second = null;
                    int chance = 0;
                    if (outs.length > 1) {
                        second = hub(call(outs[1], "getOutput"), newer);
                        chance = Math.round(100 * (Float) call(outs[1], "getChance"));
                    }
                    out.add(new Crushing.Recipe(in, main, second, chance, name()));
                }
            } catch (ReflectiveOperationException | ClassCastException e) {
                throw new IllegalStateException(e);
            }
            return out;
        }

        @Override
        public boolean accepts(ItemStack in) {
            try {
                Object stack = machineStack(in, newer);
                if (stack == null) return true; // no form in this version: never add
                Object found = newer ? call(manager(), "getRecipeForInput", constant(level, "IGNORE"), stack) : call(manager(), "getRecipeForInput", stack);
                return found != null;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return true;
            }
        }

        @Override
        public boolean add(Crushing.Recipe r) {
            try {
                Object in = machineStack(r.input(), newer);
                Object main = machineStack(r.output(), newer);
                if (in == null || main == null) return false;
                List<Object> outs = new ArrayList<>();
                outs.add(output(main, 1f));
                Object second = r.secondary() == null ? null : machineStack(r.secondary(), newer);
                if (second != null) outs.add(output(second, Math.max(1, Math.min(100, r.chance())) / 100f));
                Object outArray = Array.newInstance(output, outs.size());
                for (int i = 0; i < outs.size(); i++) Array.set(outArray, i, outs.get(i));
                Object bonusType = constant(bonus, "MULTIPLY_OUTPUT");
                Object recipeInput = input.getConstructor(newer ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class : ItemStack.class, boolean.class)
                        .newInstance(in, true);
                Object made;
                if (newer) {
                    int energy = manager().getClass().getField("INGOT_ENERGY_COST").getInt(null);
                    made = recipe.getConstructor(iInput, int.class, bonus, level, outArray.getClass())
                            .newInstance(recipeInput, energy, bonusType, constant(level, "IGNORE"), outArray);
                } else {
                    made = recipe.getConstructor(input, int.class, bonus, outArray.getClass()).newInstance(recipeInput, 2400, bonusType, outArray);
                }
                call(manager(), "addRecipe", made);
                return true;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }

        private Object output(Object stack, float chance) throws ReflectiveOperationException {
            Class<?> stackType = newer ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class : ItemStack.class;
            return output.getConstructor(stackType, float.class).newInstance(stack, chance);
        }
    }

    // ------------------------------------------------------------------ Alloy Smelter

    static final class AlloySmelter implements Alloying.Machine {
        private final boolean newer;
        private Object manager;
        private Class<?> recipe, input, output, bonus, level, machineInput, basic, nnList;

        AlloySmelter(boolean newer) {
            this.newer = newer;
        }

        private Object manager() throws ReflectiveOperationException {
            if (manager != null) return manager;
            String[] p = newer ? NEW : OLD;
            String base = newer ? "crazypants.enderio.base.recipe." : "crazypants.enderio.machine.recipe.";
            Class<?> m = find(p, newer ? base + "alloysmelter.AlloyRecipeManager" : "crazypants.enderio.machine.alloy.AlloyRecipeManager");
            recipe = find(p, base + "Recipe");
            input = find(p, base + "RecipeInput");
            output = find(p, base + "RecipeOutput");
            bonus = find(p, base + "RecipeBonusType");
            level = newer ? find(p, base + "RecipeLevel") : null;
            machineInput = find(p, newer ? base + "MachineRecipeInput" : "crazypants.enderio.machine.MachineRecipeInput");
            basic = newer ? null : find(p, base + "BasicManyToOneRecipe");
            nnList = newer ? find(p, "com.enderio.core.common.util.NNList") : null;
            if (m == null || recipe == null || input == null || machineInput == null || (newer ? level == null || nnList == null : basic == null || output == null)) {
                throw new ClassNotFoundException("Ender IO Alloy Smelter");
            }
            manager = m.getMethod("getInstance").invoke(null);
            return manager;
        }

        @Override
        public String name() {
            return "Ender IO " + (newer ? "1.12.2" : "1.7.10") + " Alloy Smelter";
        }

        @Override
        public boolean available() {
            try {
                manager();
                return true;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                return false;
            }
        }

        @Override
        public List<Alloying.Alloy> recipes() {
            List<Alloying.Alloy> out = new ArrayList<>();
            try {
                for (Object r : (Iterable<?>) call(manager(), "getRecipes")) {
                    ItemStack result = hub(call(r, "getOutput"), newer);
                    if (result == null) continue;
                    List<ItemStack> ins = new ArrayList<>();
                    for (Object in : (Object[]) call(r, "getInputs")) {
                        ItemStack s = hub(call(in, "getInput"), newer);
                        if (s == null) {
                            ins = null;
                            break;
                        }
                        ins.add(s);
                    }
                    if (ins != null && ins.size() >= 2) out.add(new Alloying.Alloy(ins, result, name()));
                }
            } catch (ReflectiveOperationException | ClassCastException e) {
                throw new IllegalStateException(e);
            }
            return out;
        }

        @Override
        public boolean accepts(Alloying.Alloy alloy) {
            if (alloy.inputs().size() > 3) return true; // three slots: cannot make it
            try {
                Class<?> stackType = newer ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class : ItemStack.class;
                List<Object> probe = new ArrayList<>();
                for (int i = 0; i < alloy.inputs().size(); i++) {
                    Object s = machineStack(alloy.inputs().get(i), newer);
                    if (s == null) return true;
                    probe.add(machineInput.getConstructor(int.class, stackType).newInstance(i, s));
                }
                Object found;
                if (newer) {
                    @SuppressWarnings("unchecked") List<Object> list = (List<Object>) nnList.getConstructor().newInstance();
                    list.addAll(probe);
                    found = call(manager(), "getRecipeForInputs", constant(level, "IGNORE"), list);
                } else {
                    Object arr = Array.newInstance(machineInput, probe.size());
                    for (int i = 0; i < probe.size(); i++) Array.set(arr, i, probe.get(i));
                    found = call(manager(), "getRecipeForInputs", arr);
                }
                return found != null;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return true;
            }
        }

        @Override
        public boolean add(Alloying.Alloy alloy) {
            if (alloy.inputs().size() > 3) return false;
            try {
                Class<?> stackType = newer ? legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class : ItemStack.class;
                Object result = machineStack(alloy.output(), newer);
                if (result == null) return false;
                List<Object> ins = new ArrayList<>();
                for (ItemStack s : alloy.inputs()) {
                    Object stack = machineStack(s, newer);
                    if (stack == null) return false;
                    ins.add(input.getConstructor(stackType, boolean.class).newInstance(stack, true));
                }
                if (newer) {
                    @SuppressWarnings("unchecked") List<Object> list = (List<Object>) nnList.getConstructor().newInstance();
                    list.addAll(ins);
                    var addRecipe = manager().getClass().getMethod("addRecipe", boolean.class, nnList, stackType, int.class, float.class, level);
                    addRecipe.invoke(manager(), true, list, result, 5000, 0.3f, constant(level, "IGNORE"));
                } else {
                    Object arr = Array.newInstance(input, ins.size());
                    for (int i = 0; i < ins.size(); i++) Array.set(arr, i, ins.get(i));
                    Object out = output.getConstructor(stackType).newInstance(result);
                    Object made = recipe.getConstructor(output, int.class, bonus, arr.getClass()).newInstance(out, 5000, constant(bonus, "NONE"), arr);
                    call(manager(), "addRecipe", basic.getConstructor(recipe).newInstance(made));
                }
                return true;
            } catch (ReflectiveOperationException | RuntimeException e) {
                return false;
            }
        }
    }
}
